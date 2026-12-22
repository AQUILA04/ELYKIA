import { NgModule, APP_INITIALIZER, ErrorHandler, LOCALE_ID } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { CommonModule, registerLocaleData } from '@angular/common';
import localeFr from '@angular/common/locales/fr';
import { HttpClientModule, HTTP_INTERCEPTORS } from '@angular/common/http';
import { RouteReuseStrategy } from '@angular/router';

import { IonicModule, IonicRouteStrategy } from '@ionic/angular';

import { AppComponent } from './app.component';
import { AppRoutingModule } from './app-routing.module';
import { CustomerAuthInterceptor } from './core/interceptors/customer-auth.interceptor';
import { HttpTelemetryInterceptor } from './core/interceptors/http-telemetry.interceptor';
import { GlobalErrorHandler } from './core/telemetry/global-error-handler';
import { UserJournalService } from './core/telemetry/user-journal.service';
import { FeatureFlagService } from './shared/services/feature-flag.service';
import { CustomerBrandingService } from './shared/services/customer-branding.service';
import { CustomerCompanyPackService } from './shared/services/customer-company-pack.service';
import { DesktopSidebarComponent } from './shared/layout/desktop-sidebar/desktop-sidebar.component';
import { DesktopTopbarComponent } from './shared/layout/desktop-topbar/desktop-topbar.component';
import { DesktopFooterComponent } from './shared/layout/desktop-footer/desktop-footer.component';

registerLocaleData(localeFr);

function initTelemetry(journal: UserJournalService): () => Promise<void> {
  return () => journal.init();
}

function initFeatureFlags(featureFlags: FeatureFlagService): () => Promise<void> {
  return () => featureFlags.init();
}

function initCompanyBranding(branding: CustomerBrandingService): () => Promise<void> {
  return () => branding.init();
}

function initCompanyPack(pack: CustomerCompanyPackService): () => Promise<void> {
  return () => pack.init();
}

@NgModule({
  declarations: [AppComponent],
  imports: [
    BrowserModule,
    CommonModule,
    HttpClientModule,
    IonicModule.forRoot(),
    AppRoutingModule,
    DesktopSidebarComponent,
    DesktopTopbarComponent,
    DesktopFooterComponent,
  ],
  providers: [
    { provide: RouteReuseStrategy, useClass: IonicRouteStrategy },
    { provide: LOCALE_ID, useValue: 'fr-FR' },
    { provide: ErrorHandler, useClass: GlobalErrorHandler },
    { provide: HTTP_INTERCEPTORS, useClass: CustomerAuthInterceptor, multi: true },
    { provide: HTTP_INTERCEPTORS, useClass: HttpTelemetryInterceptor, multi: true },
    {
      provide: APP_INITIALIZER,
      useFactory: initTelemetry,
      deps: [UserJournalService],
      multi: true,
    },
    {
      provide: APP_INITIALIZER,
      useFactory: initFeatureFlags,
      deps: [FeatureFlagService],
      multi: true,
    },
    {
      provide: APP_INITIALIZER,
      useFactory: initCompanyBranding,
      deps: [CustomerBrandingService],
      multi: true,
    },
    {
      provide: APP_INITIALIZER,
      useFactory: initCompanyPack,
      deps: [CustomerCompanyPackService],
      multi: true,
    },
  ],
  bootstrap: [AppComponent],
})
export class AppModule {}
