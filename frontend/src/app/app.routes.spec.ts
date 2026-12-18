import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from './app.routes';

describe('Application routes', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter(routes)],
    });
  });

  it('should lazy-load the catalog placeholder at /catalogo', async () => {
    const harness = await RouterTestingHarness.create();

    await harness.navigateByUrl('/catalogo');

    expect(TestBed.inject(Router).url).toBe('/catalogo');
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain('Catálogo');
  });

  it('should render the not-found page for an unknown route', async () => {
    const harness = await RouterTestingHarness.create();

    await harness.navigateByUrl('/rota-inexistente');

    expect(TestBed.inject(Router).url).toBe('/rota-inexistente');
    expect(harness.routeNativeElement?.querySelector('h1')?.textContent).toContain(
      'Página não encontrada',
    );
  });
});
