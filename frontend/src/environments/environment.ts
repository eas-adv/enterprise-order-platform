export const environment = {
  production: false,
  apiBaseUrl: 'http://localhost:8080',
  bffEnabled: false,
  oidcCustomerAuthority: 'http://localhost:8081/realms/enterprise-order-platform-customers',
  oidcStaffAuthority: 'http://localhost:8081/realms/enterprise-order-platform',
} as const;
