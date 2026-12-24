import { AsyncPipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { AuthService } from '../../core/auth/auth.service';

@Component({
  selector: 'app-public-home-page',
  imports: [AsyncPipe],
  template: `
    <section class="hero" aria-labelledby="home-title">
      <div class="hero-copy">
        <span class="eyebrow">ENTERPRISE ORDER PLATFORM</span>
        <h1 id="home-title">Gestão de pedidos e operações em um só lugar.</h1>
        <p>
          Uma plataforma integrada para acompanhar o relacionamento comercial,
          consultar produtos e organizar o ciclo de pedidos com segurança.
        </p>

        @if (auth.isAuthenticated$ | async; as authState) {
          @if (authState.isAuthenticated) {
            <p class="session-message" role="status">
              Você já está autenticado. Utilize a navegação para acessar as áreas
              disponíveis para sua conta.
            </p>
            <div class="actions" aria-label="Acesso a outra área de identidade">
              @if (!(auth.customerIsAuthenticated$ | async)) {
                <button class="secondary-button" type="button" (click)="auth.signInCustomer()">
                  Entrar como cliente
                </button>
              }
              @if (!(auth.staffIsAuthenticated$ | async)) {
                <button class="secondary-button" type="button" (click)="auth.signInStaff()">
                  Entrar como equipe
                </button>
              }
            </div>
          } @else {
            <div class="actions" aria-label="Acesso à plataforma">
              <button class="primary-button" type="button" (click)="auth.signUpCustomer()">
                Criar conta
              </button>
              <button class="secondary-button" type="button" (click)="auth.signInCustomer()">
                Entrar como cliente
              </button>
              <button class="secondary-button" type="button" (click)="auth.signInStaff()">
                Entrar como equipe
              </button>
            </div>
          }
        }
      </div>
      <div class="hero-panel" aria-hidden="true">
        <div class="panel-top"><span></span><span></span><span></span></div>
        <div class="panel-content">
          <span class="panel-label">OPERAÇÃO COMERCIAL</span>
          <div class="panel-line panel-line-wide"></div>
          <div class="panel-line panel-line-short"></div>
          <div class="panel-metrics">
            <div><span></span><strong></strong></div>
            <div><span></span><strong></strong></div>
            <div><span></span><strong></strong></div>
          </div>
          <div class="panel-table">
            <i></i><i></i><i></i>
            <i></i><i></i><i></i>
            <i></i><i></i><i></i>
          </div>
        </div>
      </div>
    </section>

    <section class="capabilities" aria-label="Recursos da plataforma">
      <article>
        <span class="capability-number">01</span>
        <h2>Conta individual ou empresarial</h2>
        <p>Crie sua identidade de acesso e complete os dados comerciais para análise.</p>
      </article>
      <article>
        <span class="capability-number">02</span>
        <h2>Fluxo com controle de acesso</h2>
        <p>As funcionalidades são disponibilizadas conforme o perfil e a situação da conta.</p>
      </article>
      <article>
        <span class="capability-number">03</span>
        <h2>Acompanhamento operacional</h2>
        <p>Consulte produtos e acompanhe as etapas do relacionamento e dos pedidos.</p>
      </article>
    </section>
  `,
  styles: [`
    :host { display: block; }
    .hero { display: grid; grid-template-columns: minmax(0, 1.15fr) minmax(17rem, .85fr); align-items: center; gap: clamp(2rem, 6vw, 5rem); min-height: 27rem; padding: clamp(1.5rem, 5vw, 4rem); overflow: hidden; border: 1px solid var(--color-border); border-radius: var(--radius-lg); background: linear-gradient(120deg, #f7faff 0%, #fff 66%); }
    .hero-copy { max-width: 42rem; }
    .eyebrow { color: var(--color-primary); font-size: .68rem; font-weight: 800; letter-spacing: .14em; }
    h1 { max-width: 42rem; margin: .85rem 0 1rem; color: #172b45; font-size: clamp(2.1rem, 4.5vw, 3.6rem); line-height: 1.08; letter-spacing: -.055em; }
    .hero-copy > p { max-width: 38rem; margin: 0; color: #586a80; font-size: 1rem; line-height: 1.75; }
    .actions { display: flex; flex-wrap: wrap; gap: .75rem; margin-top: 2rem; }
    .primary-button, .secondary-button { min-height: 2.9rem; padding: .7rem 1.25rem; border: 1px solid transparent; border-radius: .55rem; font: inherit; font-size: .85rem; font-weight: 750; cursor: pointer; }
    .primary-button { color: #fff; background: var(--color-primary); }
    .primary-button:hover { filter: brightness(.93); }
    .secondary-button { border-color: #cbd7e5; color: #213a57; background: #fff; }
    .secondary-button:hover { background: #f0f5fa; }
    button:focus-visible { outline: 3px solid #83b7f0; outline-offset: 3px; }
    .session-message { margin-top: 1.5rem !important; padding: .9rem 1rem; border-left: 3px solid var(--color-primary); border-radius: .25rem; background: #edf5fd; font-size: .85rem !important; }
    .hero-panel { justify-self: center; width: min(100%, 22rem); padding: .65rem; transform: rotate(2deg); border: 1px solid #dbe5f0; border-radius: 1rem; background: #fff; box-shadow: 0 1.5rem 4rem #1c38501a; }
    .panel-top { display: flex; gap: .3rem; padding: .45rem .5rem .8rem; border-bottom: 1px solid #edf1f6; }
    .panel-top span { width: .42rem; height: .42rem; border-radius: 50%; background: #cbd7e5; }
    .panel-content { padding: 1.1rem .85rem; }
    .panel-label { color: #7890aa; font-size: .55rem; font-weight: 800; letter-spacing: .12em; }
    .panel-line { height: .55rem; margin-top: .75rem; border-radius: 99px; background: #eaf0f6; }
    .panel-line-wide { width: 78%; }
    .panel-line-short { width: 48%; margin-top: .4rem; }
    .panel-metrics { display: grid; grid-template-columns: repeat(3, 1fr); gap: .55rem; margin: 1.4rem 0; }
    .panel-metrics div { display: grid; gap: .5rem; padding: .7rem .55rem; border: 1px solid #edf1f6; border-radius: .5rem; }
    .panel-metrics span { width: 55%; height: .35rem; border-radius: 99px; background: #dce6f1; }
    .panel-metrics strong { width: 80%; height: .75rem; border-radius: .2rem; background: #9bb9d8; }
    .panel-table { display: grid; grid-template-columns: 1.2fr 1fr .6fr; gap: .55rem; padding-top: .8rem; border-top: 1px solid #edf1f6; }
    .panel-table i { height: .42rem; border-radius: 99px; background: #edf2f7; }
    .capabilities { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 1.25rem; margin-top: 1.5rem; }
    .capabilities article { padding: 1.35rem; border: 1px solid var(--color-border); border-radius: var(--radius-lg); background: var(--color-surface); }
    .capability-number { color: var(--color-primary); font-size: .68rem; font-weight: 800; letter-spacing: .1em; }
    h2 { margin: .75rem 0 .5rem; color: var(--color-text); font-size: 1rem; }
    .capabilities p { margin: 0; color: var(--color-muted); font-size: .82rem; line-height: 1.6; }
    @media (max-width: 800px) { .hero { grid-template-columns: 1fr; } .hero-panel { width: min(80%, 22rem); } }
    @media (max-width: 600px) { .hero { gap: 2rem; padding: 1.4rem; } .hero-panel { width: 88%; } .capabilities { grid-template-columns: 1fr; } .actions { flex-direction: column; } .actions button { width: 100%; } }
  `],
})
export class PublicHomePage {
  readonly auth = inject(AuthService);
}
