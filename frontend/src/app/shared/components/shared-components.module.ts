import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MatListModule } from '@angular/material/list';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { PermissionPicklistComponent } from './permission-picklist/permission-picklist.component';
import { ArticleSelectorComponent } from '@shared/components/article-selector/article-selector.component';
import { ArticleSubstitutePickerComponent } from '@shared/components/article-substitute-picker/article-substitute-picker.component';
import { ChangeDailyStakeComponent } from '@features/credit/change-daily-stake/change-daily-stake.component';
import { CreateTontineComponent } from '@features/credit/components/create-tontine/create-tontine.component';
import { AdvancedSearchComponent } from '@features/credit/components/advanced-search/advanced-search.component';
import { ReactiveFormsModule } from '@angular/forms';
import { NgSelectModule } from '@ng-select/ng-select';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatSnackBarModule } from '@angular/material/snack-bar';
import { MatDialogModule } from '@angular/material/dialog';
import { NgxSpinnerModule } from 'ngx-spinner';
import { MatInputModule } from '@angular/material/input';
import { StockExportFilterComponent } from './stock-export-filter/stock-export-filter.component';
import { CommercialSelectorComponent } from './commercial-selector/commercial-selector.component';
import { ClientSelectComponent } from './client-select/client-select.component';
import { ArticlePhotoFieldComponent } from './article-photo-field/article-photo-field.component';
import { StatusBadgePipe } from '../pipes/status-badge.pipe';
import { BreadcrumbComponent } from '@layout/breadcrumb/breadcrumb.component';
import { IfUnitPriceDirective } from '../directives/if-unit-price.directive';
import { IfNoUnitPriceDirective } from '../directives/if-no-unit-price.directive';
import { EnvironmentRibbonComponent } from './environment-ribbon/environment-ribbon.component';

@NgModule({
    declarations: [
        PermissionPicklistComponent,
        ArticleSelectorComponent,
        ChangeDailyStakeComponent,
        CreateTontineComponent,
        AdvancedSearchComponent,
        StockExportFilterComponent,
        CommercialSelectorComponent,
        ClientSelectComponent,
        ArticlePhotoFieldComponent,
        StatusBadgePipe,
        IfUnitPriceDirective,
        IfNoUnitPriceDirective,
    ],
    imports: [
        CommonModule,
        FormsModule,
        ReactiveFormsModule,
        RouterModule,
        MatListModule,
        MatButtonModule,
        MatIconModule,
        NgSelectModule,
        MatFormFieldModule,
        MatInputModule,
        MatTooltipModule,
        MatSnackBarModule,
        MatDialogModule,
        NgxSpinnerModule,
        BreadcrumbComponent,
        EnvironmentRibbonComponent,
        ArticleSubstitutePickerComponent,
    ],
    exports: [
        PermissionPicklistComponent,
        ArticleSelectorComponent,
        ChangeDailyStakeComponent,
        CreateTontineComponent,
        AdvancedSearchComponent,
        StockExportFilterComponent,
        CommercialSelectorComponent,
        ClientSelectComponent,
        ArticlePhotoFieldComponent,
        StatusBadgePipe,
        BreadcrumbComponent,
        IfUnitPriceDirective,
        IfNoUnitPriceDirective,
        EnvironmentRibbonComponent,
        ArticleSubstitutePickerComponent,
        NgxSpinnerModule
    ]
})
export class SharedComponentsModule { }
