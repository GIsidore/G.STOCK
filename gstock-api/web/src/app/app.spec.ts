import { provideRouter } from '@angular/router';
import { TestBed } from '@angular/core/testing';
import { App } from './app';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([])],
    }).compileComponents();
  });

  it('affiche uniquement la sortie du routeur', () => {
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const racine = fixture.nativeElement as HTMLElement;

    expect(racine.querySelector('router-outlet')).not.toBeNull();
    expect(racine.textContent).not.toContain('Hello');
  });
});
