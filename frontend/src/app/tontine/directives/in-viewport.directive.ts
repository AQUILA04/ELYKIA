import { Directive, ElementRef, EventEmitter, Input, NgZone, OnChanges, OnDestroy, OnInit, Output } from '@angular/core';

/**
 * Émet `inView` quand l'élément devient visible : sentinelle du défilement infini.
 * Fonctionne dans une zone défilante (l'intersection tient compte du découpage des ancêtres).
 * La valeur liée (ex. le nombre de lignes chargées) relance l'observation : si la sentinelle
 * reste visible après un chargement, la page suivante est demandée à son tour.
 */
@Directive({
  selector: '[appInViewport]',
  standalone: false
})
export class InViewportDirective implements OnInit, OnChanges, OnDestroy {
  @Input('appInViewport') watch: unknown;
  @Output() inView = new EventEmitter<void>();
  private observer?: IntersectionObserver;

  constructor(private element: ElementRef<HTMLElement>, private zone: NgZone) { }

  ngOnInit(): void {
    if (typeof IntersectionObserver === 'undefined') {
      return;
    }
    this.zone.runOutsideAngular(() => {
      this.observer = new IntersectionObserver(entries => {
        if (entries.some(entry => entry.isIntersecting)) {
          this.zone.run(() => this.inView.emit());
        }
      }, { rootMargin: '120px' });
      this.observer.observe(this.element.nativeElement);
    });
  }

  ngOnChanges(): void {
    if (this.observer) {
      this.observer.unobserve(this.element.nativeElement);
      this.observer.observe(this.element.nativeElement);
    }
  }

  ngOnDestroy(): void {
    this.observer?.disconnect();
  }
}
