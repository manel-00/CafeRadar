import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

export interface Recommendation {
  name: string;
  lat: number;
  lon: number;
  distanceMeters: number;
  address: string | null;
  openingHours: string | null;
  reasons: string[];
}

// decorative stock photos, not pictures of the listed cafes
const PHOTOS = [
  '1501339847302-ac426a4a7cbb', '1554118811-1e0d58224f24', '1442512595331-e89e73853f31',
  '1559925393-8be0ec4767c8', '1445116572660-236099ec97a0', '1521017432531-fbd92d768814',
  '1559305616-3f99cd43e353', '1495474472287-4d71bcdd2085', '1524350876685-274059332603',
  '1511920170033-f8396924c348',
].map((id) => `https://images.unsplash.com/photo-${id}?auto=format&fit=crop&w=1000&q=80`);

@Component({
  selector: 'app-root',
  imports: [FormsModule],
  templateUrl: './app.html',
})
export class App {
  private readonly http = inject(HttpClient);

  protected readonly step = signal<'start' | 'questions' | 'results'>('start');
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly results = signal<Recommendation[]>([]);

  protected readonly questions = [
    {
      key: 'need',
      eyebrow: 'The occasion',
      text: 'What do you need right now?',
      options: [
        { value: 'WORK', icon: 'laptop', label: 'A place to work', hint: 'Laptop out, deadline near.' },
        { value: 'CHAT', icon: 'chat', label: 'Catch up with someone', hint: 'Talk over something warm.' },
        { value: 'QUICK', icon: 'cup', label: 'A quick coffee', hint: 'In, caffeinated, gone.' },
        { value: 'RELAX', icon: 'leaf', label: 'Unwind and relax', hint: 'A pause, just for you.' },
      ],
    },
    {
      key: 'craving',
      eyebrow: 'Your order',
      text: 'What are you craving?',
      options: [
        { value: 'ANY', icon: 'spark', label: 'Surprise me', hint: 'Anything goes.' },
        { value: 'COFFEE', icon: 'cup', label: 'Great coffee', hint: 'The cup comes first.' },
        { value: 'TEA', icon: 'leaf', label: 'Tea or bubble tea', hint: 'Something brewed or shaken.' },
        { value: 'SWEET', icon: 'spark', label: 'Something sweet', hint: 'Cake, pastry, ice cream.' },
        { value: 'BRUNCH', icon: 'sun', label: 'Breakfast or brunch', hint: 'A proper start.' },
        { value: 'BITE', icon: 'home', label: 'A savoury bite', hint: 'Sandwich, salad, bagel.' },
      ],
    },
    {
      key: 'seating',
      eyebrow: 'Your seat',
      text: 'Where would you rather sit?',
      options: [
        { value: 'ANY', icon: 'spark', label: 'No preference', hint: 'Wherever feels right.' },
        { value: 'INDOOR', icon: 'home', label: 'Inside', hint: 'Cosy and comfy.' },
        { value: 'OUTDOOR', icon: 'sun', label: 'Outside', hint: 'Open air, street sounds.' },
      ],
    },
    {
      key: 'smoking',
      eyebrow: 'The air',
      text: 'How about smoking?',
      options: [
        { value: 'ANY', icon: 'spark', label: "Don't mind", hint: 'Either is fine.' },
        { value: 'SMOKE_FREE', icon: 'leaf', label: 'Smoke-free', hint: 'Fresh air, please.' },
        { value: 'SMOKER', icon: 'sun', label: 'Smoking allowed', hint: 'Somewhere I can light up.' },
      ],
    },
    // a multi-select screen, so it sits before the last question, which submits on click
    { key: 'extras', eyebrow: 'The little things', text: 'Anything else?', options: [] },
    {
      key: 'radius',
      eyebrow: 'The distance',
      text: 'How far will you go?',
      options: [
        { value: 500, icon: 'pin', label: 'Around the corner', hint: 'Within 500 m.' },
        { value: 1000, icon: 'pin', label: 'A short walk', hint: 'Within 1 km.' },
        { value: 2000, icon: 'pin', label: 'A good stroll', hint: 'Within 2 km.' },
        { value: 3000, icon: 'pin', label: 'Worth a little trip', hint: 'Up to 3 km.' },
      ],
    },
  ] as const;
  protected readonly extras = [
    { key: 'wheelchair', icon: 'access', label: 'Wheelchair accessible', hint: 'Hides places marked as not accessible.' },
    { key: 'vegetarian', icon: 'leaf', label: 'Vegetarian options', hint: 'Something to eat without meat.' },
    { key: 'vegan', icon: 'leaf', label: 'Vegan options', hint: 'Fully plant-based choices.' },
    { key: 'wifi', icon: 'laptop', label: 'Wi-Fi', hint: 'Get online while you sip.' },
    { key: 'toilets', icon: 'home', label: 'Toilets', hint: 'For a longer stay.' },
    { key: 'airConditioning', icon: 'sun', label: 'Air conditioning', hint: 'Keep cool on hot days.' },
    { key: 'dogs', icon: 'spark', label: 'Dog friendly', hint: 'Bring your four-legged friend.' },
  ] as const;
  protected readonly lastQuestion = this.questions.length - 1;
  protected readonly question = signal(0);
  protected readonly pick = signal(0);
  protected readonly photos = signal(PHOTOS);
  protected readonly light = signal(document.documentElement.dataset['theme'] === 'light');

  protected answers: Record<string, string | number | boolean> = {
    need: 'WORK',
    craving: 'ANY',
    seating: 'ANY',
    smoking: 'ANY',
    radius: 1000,
    wheelchair: false,
    vegetarian: false,
    vegan: false,
    wifi: false,
    toilets: false,
    airConditioning: false,
    dogs: false,
  };
  private position?: { lat: number; lon: number };

  locate() {
    this.error.set('');
    if (!navigator.geolocation) {
      this.error.set('This browser cannot share your location.');
      return;
    }
    this.busy.set(true);
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        this.position = { lat: coords.latitude, lon: coords.longitude };
        this.busy.set(false);
        this.step.set('questions');
      },
      (e) => {
        this.busy.set(false);
        this.error.set(
          e.code === e.PERMISSION_DENIED
            ? 'Location access was denied. Allow it in your browser settings, then try again.'
            : 'Could not get your location. Try again.',
        );
      },
      { timeout: 10_000 },
    );
  }

  private advance?: ReturnType<typeof setTimeout>;

  // Mouse or tap only: keyboard users arrow through radios, which must not jump ahead.
  chosen(event: MouseEvent) {
    if (event.target instanceof HTMLInputElement) return;
    clearTimeout(this.advance); // a double click advances once
    this.advance = setTimeout(() => this.next(), 200); // long enough to see the choice
  }

  next() {
    clearTimeout(this.advance);
    if (this.question() < this.lastQuestion) this.question.update((q) => q + 1);
    else this.recommend();
  }

  back() {
    clearTimeout(this.advance);
    this.error.set('');
    this.question.update((q) => q - 1);
  }

  another() {
    this.pick.update((i) => (i + 1) % this.results().length);
  }

  toggleTheme() {
    this.light.update((v) => !v);
    const theme = this.light() ? 'light' : 'dark';
    document.documentElement.dataset['theme'] = theme;
    try {
      localStorage.setItem('caferadar-theme', theme);
    } catch {
      // storage can be blocked; the theme still applies for this visit
    }
  }

  recommend() {
    if (this.busy()) return;
    this.error.set('');
    this.busy.set(true);
    this.http
      .post<Recommendation[]>('/api/recommendations', { ...this.answers, ...this.position })
      .subscribe({
        next: (results) => {
          this.results.set(results);
          this.pick.set(0);
          this.photos.set([...PHOTOS].sort(() => Math.random() - 0.5));
          this.busy.set(false);
          this.step.set('results');
        },
        error: (e: HttpErrorResponse) => {
          this.busy.set(false);
          this.error.set(e.error?.detail ?? 'Cannot reach the server. Try again.');
        },
      });
  }

  restart() {
    this.error.set('');
    this.question.set(0);
    this.step.set('questions');
  }

  protected mapUrl(r: Recommendation) {
    return `https://www.openstreetmap.org/?mlat=${r.lat}&mlon=${r.lon}#map=18/${r.lat}/${r.lon}`;
  }
}
