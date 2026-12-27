import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { App } from './app';

describe('App', () => {
  it('sends answers and shows the recommended cafe', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const fixture = TestBed.createComponent(App);
    fixture.componentInstance.recommend();
    const req = TestBed.inject(HttpTestingController).expectOne('/api/recommendations');
    expect(req.request.body.need).toBe('WORK');
    req.flush([{ name: 'Bean', lat: 0, lon: 0, distanceMeters: 50, address: null, openingHours: null, reasons: [] }]);
    await fixture.whenStable();
    expect(fixture.nativeElement.querySelector('h2').textContent).toBe('Bean');
  });

  it('only sends the request after the last question', () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const app = TestBed.createComponent(App).componentInstance;
    const http = TestBed.inject(HttpTestingController);
    for (let i = 0; i < 5; i++) app.next(); // five screens before the last question
    http.expectNone('/api/recommendations');
    app.next();
    http.expectOne('/api/recommendations');
  });

  it('moves on when an option is clicked, once even on a double click', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app['step'].set('questions');
    await fixture.whenStable();
    const option = fixture.nativeElement.querySelector('.option') as HTMLElement;
    option.click();
    option.click();
    await new Promise((r) => setTimeout(r, 300));
    expect(app['question']()).toBe(1);
  });
});
