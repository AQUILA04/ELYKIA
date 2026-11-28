import { AsyncPipe } from '@angular/common';
import { Component, inject, OnInit } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { NavigationService } from '@core/navigation/navigation.service';
import { BreadcrumbComponent } from '@layout/breadcrumb/breadcrumb.component';
import { HeaderComponent } from '@layout/header/header.component';
import { ModuleMenuComponent } from '@layout/module-menu/module-menu.component';
import { ModuleRailComponent } from '@layout/module-rail/module-rail.component';
import { SidebarComponent } from '@layout/sidebar/sidebar.component';
import { LayoutService } from '@shared/service/layout.service';

@Component({
  selector: 'app-main-layout',
  imports: [
    AsyncPipe,
    RouterOutlet,
    HeaderComponent,
    SidebarComponent,
    BreadcrumbComponent,
    ModuleRailComponent,
    ModuleMenuComponent,
  ],
  templateUrl: './main-layout.component.html',
  styleUrl: './main-layout.component.scss',
})
export class MainLayoutComponent implements OnInit {
  readonly layoutService = inject(LayoutService);
  readonly nav = inject(NavigationService);

  ngOnInit(): void {
    this.nav.syncNavigationV2Parameter();
    this.nav.refreshNavigationData();
  }
}
