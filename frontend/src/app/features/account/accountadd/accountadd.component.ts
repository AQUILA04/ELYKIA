import { CommonModule } from '@angular/common';
import { Component, OnDestroy, OnInit, ViewEncapsulation } from '@angular/core';
import { FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, ActivatedRoute, RouterModule } from '@angular/router';
import { SharedComponentsModule } from '@shared/components/shared-components.module';
import { Subject, combineLatest } from 'rxjs';
import { map, takeUntil } from 'rxjs/operators';
import { AccountService } from '../service/account.service';
import { AlertService } from '@shared/service/alert.service';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { AuthService } from '@features/auth/service/auth.service';
import { FeatureFlagService, FeatureFlags } from '@shared/service/feature-flag.service';

@Component({
  selector: 'app-account-add',
  templateUrl: './accountadd.component.html',
  styleUrls: ['./accountadd.component.scss'],
  encapsulation: ViewEncapsulation.None,
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterModule, SharedComponentsModule],
})
export class AccountAddComponent implements OnInit, OnDestroy {
  private dateIntervalId?: ReturnType<typeof setInterval>;
  private readonly destroy$ = new Subject<void>();

  accountForm!: FormGroup;
  currentUser: any;
  isLoading = false;
  accountId?: number;
  accountNumberExists = false;
  accountNumber = '';
  currentDate = new Date();
  dualCreditEnabled = false;

  get isEditMode(): boolean {
    return !!this.accountId;
  }

  constructor(
    private formBuilder: FormBuilder,
    private accountService: AccountService,
    private router: Router,
    private route: ActivatedRoute,
    private alertService: AlertService,
    private tokenStorage: TokenStorageService,
    private authService: AuthService,
    private featureFlagService: FeatureFlagService
  ) {
    this.tokenStorage.checkConnectedUser();
    this.accountForm = this.formBuilder.group({
      accountNumber: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(10)]],
      clientId: ['', Validators.required],
      accountBalance: ['', [Validators.required, Validators.min(500), Validators.max(2000000)]]
    });
  }

  ngOnInit(): void {
    this.dualCreditEnabled = this.featureFlagService.isFeatureEnabled(FeatureFlags.DualCreditAuthorization);
    this.currentUser = this.authService.getCurrentUser();

    combineLatest([this.route.params, this.route.queryParams]).pipe(
      takeUntil(this.destroy$),
      map(([params, queryParams]) => ({
        accountId: params['id'] ? +params['id'] : undefined,
        queryParams
      }))
    ).subscribe(({ accountId, queryParams }) => {
      this.accountId = accountId;
      if (accountId) {
        this.loadAccount(accountId);
        return;
      }

      const totalAccounts = queryParams['totalAccounts'] ? +queryParams['totalAccounts'] : 0;
      const nextAccountNumber = (totalAccounts + 1).toString().padStart(4, '0');
      const generatedAccountNumber = `002102${nextAccountNumber}`;
      this.accountNumber = generatedAccountNumber;
      this.accountForm.patchValue({ accountNumber: generatedAccountNumber });
    });

    this.dateIntervalId = setInterval(() => {
      this.currentDate = new Date();
    }, 1000);
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
    if (this.dateIntervalId) {
      clearInterval(this.dateIntervalId);
    }
  }

  checkAccountNumberUnique(accountNumber: string): void {
    this.accountService.checkAccountNumberExists(accountNumber).subscribe({
      next: (exists) => {
        this.accountNumberExists = exists;
      },
      error: (error) => {
        console.error('Erreur lors de la vérification du numéro de compte', error);
      }
    });
  }

  loadAccount(accountId: number): void {
    this.isLoading = true;
    this.accountService.getAccountById(accountId).subscribe({
      next: (res) => {
        const account = res.data;
        this.accountForm.patchValue({
          accountNumber: account.accountNumber,
          clientId: account.client.id,
          accountBalance: account.accountBalance
        });
        this.isLoading = false;
      },
      error: (error) => {
        console.error('Erreur lors du chargement du compte', error);
        this.alertService.showError('Erreur lors du chargement du compte');
        this.isLoading = false;
      }
    });
  }

  onSubmit(): void {
    if (this.accountForm.invalid || this.accountNumberExists) {
      this.accountForm.markAllAsTouched();
      return;
    }

    this.isLoading = true;
    const formData = { ...this.accountForm.value };

    if (this.accountId) {
      this.accountService.updateAccount(this.accountId, formData).subscribe({
        next: () => {
          this.alertService.showSuccess('Compte mis à jour avec succès');
          this.router.navigate(['/account/list']);
        },
        error: (error) => {
          this.alertService.showError(this.serverMessage(error, 'Erreur lors de la mise à jour du compte'));
          this.isLoading = false;
        }
      });
    } else {
      this.accountService.addAccount(formData).subscribe({
        next: () => {
          this.alertService.showSuccess('Compte ajouté avec succès');
          this.router.navigate(['/account/list']);
        },
        error: (error) => {
          this.alertService.showError(this.serverMessage(error, 'Erreur lors de l\'ajout du compte'));
          this.isLoading = false;
        }
      });
    }
  }

  onCancel(): void {
    this.router.navigate(['/account/list']);
  }

  private serverMessage(error: { error?: { message?: string } }, fallback: string): string {
    const message = error?.error?.message;
    if (message && !message.startsWith('Http failure response')) {
      return message;
    }
    return fallback;
  }
}
