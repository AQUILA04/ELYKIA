import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule } from '@angular/material/paginator';
import { MatTooltipModule } from '@angular/material/tooltip';
import { MatButtonModule } from '@angular/material/button';
import { SharedComponentsModule } from '@shared/components/shared-components.module';
import { Component, OnInit, ViewChild } from '@angular/core';
import { MatPaginator, PageEvent } from '@angular/material/paginator';
import { MatDialog } from '@angular/material/dialog';
import {
  customerPaymentCollectionModeLabel,
  CUSTOMER_PAYMENT_COLLECTION_MODE_KEY,
  ParameterService,
  MOBILE_DEVICE_RESTRICTION_PARAMETER_KEY
} from '../parameter.service';
import { Parameter } from '../parameter.model';
import { ParameterEditComponent } from '../parameter-edit/parameter-edit.component';
import { NgxSpinnerService } from 'ngx-spinner';
import { ToastrService } from 'ngx-toastr';
import { FeatureFlagService, FeatureFlags } from '@shared/service/feature-flag.service';
import { UnitPriceVisibilityService } from '@shared/service/unit-price-visibility.service';
import { AlertService } from '@shared/service/alert.service';

@Component({
  selector: 'app-parameter-list',
  templateUrl: './parameter-list.component.html',
  styleUrls: ['./parameter-list.component.scss'],
  standalone: true,
  imports: [CommonModule, RouterModule, MatIconModule, MatPaginatorModule, MatTooltipModule, MatButtonModule, SharedComponentsModule],
})
export class ParameterListComponent implements OnInit {
  parameters: Parameter[] = [];
  totalElements = 0;
  pageSize = 10;
  currentPage = 0;
  searchTerm = '';
  mobileDeviceManagementEnabled = false;
  mobileDeviceRestrictionParameter: Parameter | null = null;
  updatingMobileDeviceRestriction = false;

  @ViewChild(MatPaginator) paginator!: MatPaginator;

  constructor(
    private parameterService: ParameterService,
    private dialog: MatDialog,
    private spinner: NgxSpinnerService,
    private toastr: ToastrService,
    private featureFlagService: FeatureFlagService,
    private unitPriceVisibility: UnitPriceVisibilityService,
    private alertService: AlertService
  ) { }

  ngOnInit(): void {
    this.unitPriceVisibility.refresh(true).subscribe();
    this.mobileDeviceManagementEnabled = this.featureFlagService.isFeatureEnabled(
      FeatureFlags.MobileDeviceManagement
    );
    this.loadParameters();
    if (this.mobileDeviceManagementEnabled) {
      this.loadMobileDeviceRestrictionParameter();
    }
  }

  loadParameters(): void {
    this.spinner.show();
    this.parameterService.getAll(this.currentPage, this.pageSize).subscribe({
      next: (response) => {
        this.parameters = response.data.content;
        this.totalElements = response.data.page.totalElements;
        this.spinner.hide();
      },
      error: (error) => {
        this.spinner.hide();
        this.toastr.error('Erreur lors du chargement des paramètres', 'Erreur');
      }
    });
  }

  onPageChange(event: PageEvent): void {
    this.currentPage = event.pageIndex;
    this.pageSize = event.pageSize;
    this.loadParameters();
  }

  refresh(): void {
    this.loadParameters();
  }

  addParameter(): void {
    const dialogRef = this.dialog.open(ParameterEditComponent, {
      width: '600px',
      data: { mode: 'create' }
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.unitPriceVisibility.refresh(true).subscribe();
        this.loadParameters();
      }
    });
  }

  editParameter(parameter: Parameter): void {
    const dialogRef = this.dialog.open(ParameterEditComponent, {
      width: '600px',
      data: { mode: 'edit', parameter: parameter }
    });

    dialogRef.afterClosed().subscribe(result => {
      if (result) {
        this.unitPriceVisibility.refresh(true).subscribe();
        this.loadParameters();
      }
    });
  }

  deleteParameter(id: number): void {
    this.alertService
      .showDeleteConfirmation('Vous ne pourrez pas revenir en arrière !')
      .then((confirmed) => {
        if (confirmed) {
          this.spinner.show();
          this.parameterService.delete(id).subscribe({
            next: () => {
              this.spinner.hide();
              this.alertService.toastSuccess('Paramètre supprimé avec succès', 'Succès');
              this.unitPriceVisibility.refresh(true).subscribe();
              this.loadParameters();
            },
            error: () => {
              this.spinner.hide();
              this.alertService.toastError('Erreur lors de la suppression du paramètre', 'Erreur');
            }
          });
        }
      });
  }

  isBoolean(value: string): boolean {
    return value === 'true' || value === 'false';
  }

  formatValue(value: string): string {
    if (value === 'true') return 'OUI';
    if (value === 'false') return 'NON';
    return value;
  }

  displayValue(param: Parameter): string {
    if (param.key === CUSTOMER_PAYMENT_COLLECTION_MODE_KEY) {
      return customerPaymentCollectionModeLabel(param.value) ?? param.value;
    }
    return param.value;
  }

  loadMobileDeviceRestrictionParameter(): void {
    this.parameterService.getByKey(MOBILE_DEVICE_RESTRICTION_PARAMETER_KEY).subscribe({
      next: (parameter) => {
        this.mobileDeviceRestrictionParameter = parameter;
      },
      error: () => {
        this.mobileDeviceRestrictionParameter = null;
      },
    });
  }

  toggleMobileDeviceRestriction(enabled: boolean): void {
    if (!this.mobileDeviceRestrictionParameter?.id) {
      return;
    }
    this.updatingMobileDeviceRestriction = true;
    const updated: Parameter = {
      ...this.mobileDeviceRestrictionParameter,
      value: enabled ? 'true' : 'false',
    };
    this.parameterService.update(this.mobileDeviceRestrictionParameter.id, updated).subscribe({
      next: (parameter) => {
        this.mobileDeviceRestrictionParameter = parameter;
        this.updatingMobileDeviceRestriction = false;
        this.toastr.success('Contrôle des appareils mobiles mis à jour', 'Succès');
        this.loadParameters();
      },
      error: () => {
        this.updatingMobileDeviceRestriction = false;
        this.toastr.error('Erreur lors de la mise à jour du paramètre', 'Erreur');
      },
    });
  }

  isMobileDeviceRestrictionEnabled(): boolean {
    return this.mobileDeviceRestrictionParameter?.value === 'true';
  }
}

