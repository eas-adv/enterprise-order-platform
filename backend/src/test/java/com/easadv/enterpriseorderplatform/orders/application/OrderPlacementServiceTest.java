package com.easadv.enterpriseorderplatform.orders.application;

import com.easadv.enterpriseorderplatform.audit.application.AuditRecorder;
import com.easadv.enterpriseorderplatform.catalog.application.contract.OrderProductSnapshot;
import com.easadv.enterpriseorderplatform.catalog.application.contract.ProductOrderDirectory;
import com.easadv.enterpriseorderplatform.customers.application.contract.CustomerOrderDirectory;
import com.easadv.enterpriseorderplatform.customers.application.contract.OrderCustomerSnapshot;
import com.easadv.enterpriseorderplatform.identity.application.contract.CustomerIdentityLookup;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryReservation;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryReservationRelease;
import com.easadv.enterpriseorderplatform.orders.domain.FulfillmentMethod;
import com.easadv.enterpriseorderplatform.orders.domain.OrderCancellationReason;
import com.easadv.enterpriseorderplatform.orders.domain.OrderStatus;
import java.time.Instant;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderPlacementServiceTest {
    @Mock OrderStore store;
    @Mock CustomerIdentityLookup identities;
    @Mock CustomerOrderDirectory customers;
    @Mock ProductOrderDirectory products;
    @Mock OrderInventoryReservation inventory;
    @Mock OrderInventoryReservationRelease inventoryRelease;
    @Mock AuditRecorder audit;

    private OrderPlacementService service;
    private final UUID customerId = UUID.randomUUID();
    private final UUID productA = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private final UUID productB = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private final String issuer = "https://issuer.example/realm";
    private final String subject = "customer-subject";

    @BeforeEach
    void setUp() {
        service = new OrderPlacementService(store, identities, customers, products, inventory, inventoryRelease,
                audit, new ObjectMapper());
        lenient().when(identities.findCustomerId(issuer, subject)).thenReturn(Optional.of(customerId));
        lenient().when(customers.getOrderEligibleCustomer(customerId)).thenReturn(
                new OrderCustomerSnapshot(customerId, "Customer Name", "12345678901"));
        lenient().when(products.getOrderEligibleProduct(productA)).thenReturn(
                new OrderProductSnapshot(productA, "SKU-A", "Product A", new BigDecimal("10.00"), "BRL"));
        lenient().when(products.getOrderEligibleProduct(productB)).thenReturn(
                new OrderProductSnapshot(productB, "SKU-B", "Product B", new BigDecimal("5.50"), "BRL"));
        lenient().when(store.claimIdempotency(eq(customerId), eq("CREATE_ORDER"), anyString(), any(), any(), any()))
                .thenReturn(true);
    }

    @Test
    void createsConfirmedOrderWithServerPriceSnapshotsAndAtomicReservationCommand() {
        PlaceOrderCommand request = collectionOrder(List.of(
                new OrderLineCommand(productA, 2L),
                new OrderLineCommand(productB, 3L)));

        String response = service.place(issuer, subject, "order-key-001", request);

        assertTrue(response.contains("\"status\":\"CONFIRMED\""));
        assertTrue(response.contains("\"total\":\"36.50\""));
        ArgumentCaptor<OrderHeaderData> header = ArgumentCaptor.forClass(OrderHeaderData.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List> lines = ArgumentCaptor.forClass(List.class);
        verify(store).saveOrder(header.capture(), lines.capture());
        assertEquals(customerId, header.getValue().customerId());
        assertEquals(new BigDecimal("36.50"), header.getValue().total());
        assertEquals(2, lines.getValue().size());
        verify(inventory).reserveForOrder(any(UUID.class), argThat(items -> items.size() == 2));
        verify(audit).record(argThat(event -> event.action().equals("ORDER_CREATED")));
        verify(store).completeIdempotency(eq(customerId), eq("CREATE_ORDER"), eq("order-key-001"), eq(201), anyString());
    }

    @Test
    void canonicalizationIgnoresLineSubmissionOrderAndReplaysOriginalResponse() {
        PlaceOrderCommand first = collectionOrder(List.of(
                new OrderLineCommand(productA, 2L), new OrderLineCommand(productB, 1L)));
        String original = service.place(issuer, subject, "stable-key", first);
        ArgumentCaptor<byte[]> capturedHash = ArgumentCaptor.forClass(byte[].class);
        verify(store).claimIdempotency(eq(customerId), eq("CREATE_ORDER"), eq("stable-key"),
                capturedHash.capture(), any(), any());

        when(store.claimIdempotency(eq(customerId), eq("CREATE_ORDER"), eq("stable-key"), any(), any(), any()))
                .thenReturn(false);
        when(store.findIdempotency(customerId, "CREATE_ORDER", "stable-key"))
                .thenReturn(Optional.of(new IdempotencyReplay(capturedHash.getValue(), 201, original)));

        PlaceOrderCommand reordered = collectionOrder(List.of(
                new OrderLineCommand(productB, 1L), new OrderLineCommand(productA, 2L)));
        String replay = service.place(issuer, subject, "stable-key", reordered);

        assertEquals(original, replay);
        verify(products, times(2)).getOrderEligibleProduct(any());
    }

    @Test
    void sameIdempotencyKeyWithDifferentPayloadConflictsBeforeCreatingAnotherOrder() {
        PlaceOrderCommand originalRequest = collectionOrder(List.of(new OrderLineCommand(productA, 1L)));
        service.place(issuer, subject, "conflict-key", originalRequest);
        ArgumentCaptor<byte[]> capturedHash = ArgumentCaptor.forClass(byte[].class);
        verify(store).claimIdempotency(eq(customerId), eq("CREATE_ORDER"), eq("conflict-key"),
                capturedHash.capture(), any(), any());

        when(store.claimIdempotency(eq(customerId), eq("CREATE_ORDER"), eq("conflict-key"), any(), any(), any()))
                .thenReturn(false);
        when(store.findIdempotency(customerId, "CREATE_ORDER", "conflict-key"))
                .thenReturn(Optional.of(new IdempotencyReplay(capturedHash.getValue(), 201, "{\"original\":true}")));

        PlaceOrderCommand changed = collectionOrder(List.of(new OrderLineCommand(productA, 2L)));
        assertThrows(OrderIdempotencyConflictException.class,
                () -> service.place(issuer, subject, "conflict-key", changed));
        verify(store, times(1)).saveOrder(any(), any());
    }

    @Test
    void rejectsDuplicateProductsBeforeClaimingIdempotency() {
        PlaceOrderCommand duplicate = collectionOrder(List.of(
                new OrderLineCommand(productA, 1L), new OrderLineCommand(productA, 2L)));
        assertThrows(OrderPlacementException.class,
                () -> service.place(issuer, subject, "duplicate-key", duplicate));
        verify(store, never()).claimIdempotency(any(), anyString(), anyString(), any(), any(), any());
    }

    @Test
    void customerOwnerCanCancelConfirmedOrderAndReleaseReservation() {
        UUID orderId = UUID.randomUUID();
        OrderHeaderData header = new OrderHeaderData(orderId, customerId, "Customer Name", "12345678901",
                OrderStatus.CONFIRMED, FulfillmentMethod.CUSTOMER_COLLECTION, null, "BRL",
                BigDecimal.ZERO.setScale(2), Instant.now());
        when(store.findDetail(orderId)).thenReturn(Optional.of(new OrderDetailData(header, List.of())));
        when(store.cancelConfirmedOrder(eq(orderId), eq("CUSTOMER_REQUEST"), isNull(),
                eq(issuer), eq(subject), any(Instant.class))).thenReturn(true);

        service.cancel(issuer, subject, orderId, true, false,
                OrderCancellationReason.CUSTOMER_REQUEST, null);

        verify(store).cancelConfirmedOrder(eq(orderId), eq("CUSTOMER_REQUEST"), isNull(),
                eq(issuer), eq(subject), any(Instant.class));
        verify(inventoryRelease).releaseOrderReservations(orderId);
        verify(audit).record(argThat(event -> event.action().equals("ORDER_CANCELLED")));
    }

    @Test
    void fulfillmentOperatorMayCancelForOperationalReasonsButNotAdministrativeCorrection() {
        UUID orderId = UUID.randomUUID();
        OrderHeaderData header = new OrderHeaderData(orderId, customerId, "Customer Name", "12345678901",
                OrderStatus.CONFIRMED, FulfillmentMethod.CUSTOMER_COLLECTION, null, "BRL",
                BigDecimal.ZERO.setScale(2), Instant.now());
        when(store.findDetail(orderId)).thenReturn(Optional.of(new OrderDetailData(header, List.of())));
        when(store.cancelConfirmedOrder(eq(orderId), eq("DUPLICATE_ORDER"), isNull(),
                eq(issuer), eq("fulfillment-operator"), any(Instant.class))).thenReturn(true);

        service.cancel(issuer, "fulfillment-operator", orderId, false, false,
                OrderCancellationReason.DUPLICATE_ORDER, null);

        verify(inventoryRelease).releaseOrderReservations(orderId);
        verify(audit).record(argThat(event -> "ORDER_CANCELLED".equals(event.action())));
        assertThrows(OrderCancellationNotPermittedException.class,
                () -> service.cancel(issuer, "fulfillment-operator", orderId, false, false,
                        OrderCancellationReason.ADMINISTRATIVE_CORRECTION, null));
    }

    @Test
    void administratorMayUseAdministrativeCancellationReason() {
        UUID orderId = UUID.randomUUID();
        OrderHeaderData header = new OrderHeaderData(orderId, customerId, "Customer Name", "12345678901",
                OrderStatus.CONFIRMED, FulfillmentMethod.CUSTOMER_COLLECTION, null, "BRL",
                BigDecimal.ZERO.setScale(2), Instant.now());
        when(store.findDetail(orderId)).thenReturn(Optional.of(new OrderDetailData(header, List.of())));
        when(store.cancelConfirmedOrder(eq(orderId), eq("ADMINISTRATIVE_CORRECTION"), isNull(),
                eq(issuer), eq("administrator"), any(Instant.class))).thenReturn(true);

        service.cancel(issuer, "administrator", orderId, false, true,
                OrderCancellationReason.ADMINISTRATIVE_CORRECTION, null);

        verify(inventoryRelease).releaseOrderReservations(orderId);
        verify(audit).record(argThat(event -> "ORDER_CANCELLED".equals(event.action())));
    }

    @Test
    void customerMayOnlyUseCustomerRequestCancellationReason() {
        UUID orderId = UUID.randomUUID();
        OrderHeaderData header = new OrderHeaderData(orderId, customerId, "Customer Name", "12345678901",
                OrderStatus.CONFIRMED, FulfillmentMethod.CUSTOMER_COLLECTION, null, "BRL",
                BigDecimal.ZERO.setScale(2), Instant.now());
        when(store.findDetail(orderId)).thenReturn(Optional.of(new OrderDetailData(header, List.of())));

        assertThrows(OrderCancellationNotPermittedException.class,
                () -> service.cancel(issuer, subject, orderId, true, false,
                        OrderCancellationReason.DUPLICATE_ORDER, null));
        assertThrows(OrderCancellationNotPermittedException.class,
                () -> service.cancel(issuer, subject, orderId, true, false,
                        OrderCancellationReason.OPERATIONAL_ISSUE, null));
        verify(store, never()).cancelConfirmedOrder(any(), anyString(), any(), anyString(), anyString(), any());
        verify(inventoryRelease, never()).releaseOrderReservations(any());
    }

    @Test
    void customerCannotCancelAnotherCustomersOrder() {
        UUID orderId = UUID.randomUUID();
        UUID otherCustomer = UUID.randomUUID();
        OrderHeaderData header = new OrderHeaderData(orderId, otherCustomer, "Other Customer", "12345678901",
                OrderStatus.CONFIRMED, FulfillmentMethod.CUSTOMER_COLLECTION, null, "BRL",
                BigDecimal.ZERO.setScale(2), Instant.now());
        when(store.findDetail(orderId)).thenReturn(Optional.of(new OrderDetailData(header, List.of())));

        assertThrows(OrderNotFoundException.class, () -> service.cancel(issuer, subject, orderId,
                true, false, OrderCancellationReason.CUSTOMER_REQUEST, null));
        verify(store, never()).cancelConfirmedOrder(any(), anyString(), any(), anyString(), anyString(), any());
        verify(inventoryRelease, never()).releaseOrderReservations(any());
    }

    @Test
    void cancellationRequiresConfirmedStateAndDoesNotReleaseReservationOnConflict() {
        UUID orderId = UUID.randomUUID();
        OrderHeaderData header = new OrderHeaderData(orderId, customerId, "Customer Name", "12345678901",
                OrderStatus.CONFIRMED, FulfillmentMethod.CUSTOMER_COLLECTION, null, "BRL",
                BigDecimal.ZERO.setScale(2), Instant.now());
        when(store.findDetail(orderId)).thenReturn(Optional.of(new OrderDetailData(header, List.of())));
        when(store.cancelConfirmedOrder(eq(orderId), eq("CUSTOMER_REQUEST"), isNull(),
                eq(issuer), eq(subject), any(Instant.class))).thenReturn(false);

        assertThrows(OrderLifecycleConflictException.class, () -> service.cancel(issuer, subject, orderId,
                true, false, OrderCancellationReason.CUSTOMER_REQUEST, null));
        verify(inventoryRelease, never()).releaseOrderReservations(any());
        verify(audit, never()).record(any());
    }

    private PlaceOrderCommand collectionOrder(List<OrderLineCommand> lines) {
        return new PlaceOrderCommand(FulfillmentMethod.CUSTOMER_COLLECTION, lines, null);
    }
}
