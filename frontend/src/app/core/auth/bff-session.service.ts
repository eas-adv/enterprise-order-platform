import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import {
  BehaviorSubject,
  Observable,
  Subject,
  catchError,
  firstValueFrom,
  map,
  of,
  switchMap,
  tap,
  throwError,
} from 'rxjs';
import { environment } from '../../../environments/environment';

export type BffRealm = 'CUSTOMER' | 'STAFF';
export type BffAuthorizationIntent = 'SIGN_IN' | 'SIGN_UP';

export interface BffSessionAccount {
  accountId: string;
  issuer: string;
  realm: string;
  status: string;
  addedAt: string;
  accessTokenExpiresAt: string;
  active: boolean;
}

export interface BffSessionContext {
  browserSessionId: string;
  activeAccountId: string | null;
  contextVersion: number;
  expiresAt: string;
  accounts: BffSessionAccount[];
}

export interface BffIdentityContext {
  username: string;
  issuer: string;
  roles: string[];
}

interface CsrfTokenResponse {
  token: string;
  headerName: string;
  parameterName: string;
}

interface AuthorizationStartResponse {
  authorizationPath: string;
}

@Injectable({ providedIn: 'root' })
export class BffSessionService {
  private readonly http = inject(HttpClient);
  private readonly contextSubject = new BehaviorSubject<BffSessionContext | null>(null);
  private readonly identitySubject = new BehaviorSubject<BffIdentityContext | null>(null);
  private readonly initializedSubject = new BehaviorSubject<boolean>(!environment.bffEnabled);
  private readonly contextVersionChangedSubject = new Subject<void>();
  private channel: BroadcastChannel | null = null;
  private listenersInstalled = false;

  readonly context$ = this.contextSubject.asObservable();
  readonly identity$ = this.identitySubject.asObservable();
  readonly initialized$ = this.initializedSubject.asObservable();
  readonly contextVersionChanged$ = this.contextVersionChangedSubject.asObservable();

  get currentContext(): BffSessionContext | null {
    return this.contextSubject.value;
  }

  get currentIdentity(): BffIdentityContext | null {
    return this.identitySubject.value;
  }

  get activeAccount(): BffSessionAccount | null {
    const context = this.currentContext;
    return context?.accounts.find((account) => account.accountId === context.activeAccountId) ?? null;
  }

  async initialize(): Promise<void> {
    if (!environment.bffEnabled) {
      this.initializedSubject.next(true);
      return;
    }
    this.installCrossTabSynchronization();
    try {
      await firstValueFrom(this.ensureCsrf().pipe(switchMap(() => this.refreshContext())));
    } catch {
      this.clearContext();
    } finally {
      this.initializedSubject.next(true);
    }
  }

  ensureCsrf(): Observable<void> {
    return this.http.get<CsrfTokenResponse>('/bff/csrf', {
      withCredentials: true,
      headers: new HttpHeaders({ 'Cache-Control': 'no-store' }),
    }).pipe(map(() => undefined));
  }

  refreshContext(): Observable<BffSessionContext | null> {
    if (!environment.bffEnabled) return of(null);
    return this.fetchContext().pipe(
      tap((context) => this.applyContext(context)),
      switchMap((context) => this.loadIdentity(context).pipe(
        tap((identity) => this.identitySubject.next(identity)),
        map(() => context),
      )),
      catchError((error: unknown) => {
        const status = (error as { status?: number } | null)?.status;
        if (status === 401 || status === 403) {
          this.clearContext();
          return of(null);
        }
        return throwError(() => error);
      }),
    );
  }

  selectAccount(accountId: string): Observable<BffSessionContext> {
    const current = this.currentContext;
    if (!current || !accountId) {
      return throwError(() => new Error('Uma sessão BFF e uma conta válida são necessárias.'));
    }
    return this.ensureCsrf().pipe(
      switchMap(() => this.http.post<BffSessionContext>('/bff/accounts/select', {
        accountId,
        expectedContextVersion: current.contextVersion,
      }, { withCredentials: true })),
      tap((context) => {
        this.applyContext(context);
      }),
      switchMap((context) => this.loadIdentity(context).pipe(
        tap((identity) => this.identitySubject.next(identity)),
        map(() => context),
      )),
      catchError((error: unknown) => {
        if ((error as { status?: number } | null)?.status === 409) {
          this.refreshContext().subscribe();
        }
        return throwError(() => error);
      }),
    );
  }

  beginAccountAuthorization(
    realm: BffRealm,
    intent: BffAuthorizationIntent = 'SIGN_IN',
  ): void {
    const registrationId = realm === 'CUSTOMER' ? 'customer-bff' : 'staff-bff';
    if (!this.currentContext) {
      const prompt = intent === 'SIGN_UP' ? '?prompt=create' : '';
      window.location.assign(`/oauth2/authorization/${registrationId}${prompt}`);
      return;
    }

    const intentQuery = intent === 'SIGN_UP' ? '?intent=SIGN_UP' : '';
    this.ensureCsrf().pipe(
      switchMap(() => this.http.post<AuthorizationStartResponse>(
        `/bff/accounts/authorize${intentQuery}`,
        { realm },
        { withCredentials: true },
      )),
    ).subscribe({
      next: (response) => window.location.assign(response.authorizationPath),
    });
  }

  removeAccount(accountId: string): Observable<BffSessionContext> {
    const current = this.currentContext;
    if (!current) return throwError(() => new Error('A sessão BFF não está disponível.'));
    return this.ensureCsrf().pipe(
      switchMap(() => this.http.delete<BffSessionContext>(
        `/bff/accounts/${encodeURIComponent(accountId)}`,
        {
          withCredentials: true,
          headers: new HttpHeaders({ 'X-EOP-Context-Version': String(current.contextVersion) }),
        },
      )),
      tap((context) => {
        this.applyContext(context);
      }),
      switchMap((context) => this.loadIdentity(context).pipe(
        tap((identity) => this.identitySubject.next(identity)),
        map(() => context),
      )),
    );
  }

  logout(): void {
    this.ensureCsrf().pipe(
      switchMap(() => this.http.post<void>('/bff/logout', {}, { withCredentials: true })),
      catchError(() => of(undefined)),
      tap(() => {
        this.clearContext();
        window.location.assign('/');
      }),
    ).subscribe();
  }

  private loadIdentity(context: BffSessionContext): Observable<BffIdentityContext | null> {
    if (!context.activeAccountId) return of(null);
    return this.http.get<BffIdentityContext>('/api/auth/context', {
      withCredentials: true,
      headers: new HttpHeaders({
        'X-EOP-Context-Version': String(context.contextVersion),
        'Cache-Control': 'no-store',
      }),
    }).pipe(catchError((error: unknown) => {
      const status = (error as { status?: number } | null)?.status;
      if (status === 401) {
        return this.fetchContext().pipe(
          tap((context) => this.applyContext(context)),
          map(() => null),
          catchError(() => {
            this.clearContext();
            return of(null);
          }),
        );
      }
      return status === 409 ? of(null) : throwError(() => error);
    }));
  }

  private fetchContext(): Observable<BffSessionContext> {
    return this.http.get<BffSessionContext>('/bff/session', {
      withCredentials: true,
      headers: new HttpHeaders({ 'Cache-Control': 'no-store' }),
    });
  }

  private applyContext(context: BffSessionContext): void {
    const previous = this.contextSubject.value;
    const previousActive = previous?.accounts.find(
      (account) => account.accountId === previous.activeAccountId,
    );
    const nextActive = context.accounts.find(
      (account) => account.accountId === context.activeAccountId,
    );
    const identityContextChanged = previous === null || (
      previous.contextVersion !== context.contextVersion
      || previous.activeAccountId !== context.activeAccountId
      || previousActive?.status !== nextActive?.status
      || previousActive?.realm !== nextActive?.realm
    );
    if (identityContextChanged) {
      this.identitySubject.next(null);
      if (previous !== null) this.contextVersionChangedSubject.next();
      this.broadcastContextVersion(context.contextVersion);
    }
    this.contextSubject.next(context);
  }

  private clearContext(): void {
    const hadContext = this.contextSubject.value !== null;
    this.identitySubject.next(null);
    this.contextSubject.next(null);
    if (hadContext) {
      this.contextVersionChangedSubject.next();
      this.broadcastContextVersion(null);
    }
  }

  private installCrossTabSynchronization(): void {
    if (this.listenersInstalled || typeof window === 'undefined') return;
    this.listenersInstalled = true;

    if (typeof BroadcastChannel !== 'undefined') {
      this.channel = new BroadcastChannel('eop-bff-context');
      this.channel.onmessage = (event: MessageEvent<unknown>) => {
        const message = event.data as { type?: string; version?: number | null } | null;
        if (message?.type === 'context-changed') {
          this.refreshContext().subscribe();
        }
      };
    }

    window.addEventListener('focus', this.refreshOnFocus);
    document.addEventListener('visibilitychange', this.refreshOnVisibility);
  }

  private readonly refreshOnFocus = (): void => {
    this.refreshContext().subscribe();
  };

  private readonly refreshOnVisibility = (): void => {
    if (document.visibilityState === 'visible') this.refreshContext().subscribe();
  };

  private broadcastContextVersion(version: number | null): void {
    this.channel?.postMessage({ type: 'context-changed', version });
  }
}
