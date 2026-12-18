import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

@Component({
  selector: 'app-feature-placeholder-page',
  template: `
    <section class="page-heading">
      <span class="eyebrow">ÁREA DA PLATAFORMA</span>
      <h1>{{ title }}</h1>
      <p>{{ description }}</p>
    </section>
    <section class="notice-card" aria-labelledby="availability-title">
      <span class="notice-icon" aria-hidden="true">◇</span>
      <div>
        <h2 id="availability-title">Estrutura inicial disponível</h2>
        <p>Esta área faz parte da arquitetura da aplicação. Sua funcionalidade será implementada na etapa correspondente, após a conclusão das dependências de autenticação, autorização e integração com a API.</p>
        <span class="status-label">Funcionalidade ainda não habilitada</span>
      </div>
    </section>
  `,
  styles: [`
    :host { display: block; }
    .page-heading { margin-bottom: 2rem; }
    .eyebrow { color: var(--color-muted); font-size: .68rem; font-weight: 750; letter-spacing: .12em; }
    h1 { margin: .55rem 0 .6rem; color: var(--color-text); font-size: clamp(1.7rem, 3vw, 2.25rem); letter-spacing: -.04em; }
    .page-heading p { max-width: 48rem; margin: 0; color: var(--color-muted); line-height: 1.65; }
    .notice-card { display: flex; gap: 1rem; max-width: 58rem; padding: 1.5rem; border: 1px solid var(--color-border); border-radius: var(--radius-lg); background: var(--color-surface); box-shadow: var(--shadow-card); }
    .notice-icon { display: grid; width: 2.5rem; height: 2.5rem; flex: 0 0 auto; place-items: center; border-radius: .7rem; color: var(--color-primary); background: #edf5fd; font-size: 1.4rem; }
    h2 { margin: .1rem 0 .55rem; font-size: 1rem; }
    .notice-card p { margin: 0 0 1rem; color: var(--color-muted); font-size: .9rem; line-height: 1.65; }
    .status-label { display: inline-flex; padding: .35rem .6rem; border-radius: 99px; color: #77520a; background: #fff6dc; font-size: .7rem; font-weight: 700; }
  `],
})
export class FeaturePlaceholderPage {
  private readonly route = inject(ActivatedRoute);
  readonly title = this.route.snapshot.data['pageTitle'] as string;
  readonly description = this.route.snapshot.data['pageDescription'] as string;
}
