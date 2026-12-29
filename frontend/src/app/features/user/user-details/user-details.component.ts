import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { NgxPermissionsModule } from 'ngx-permissions';
import { SharedComponentsModule } from '@shared/components/shared-components.module';
import { Component, OnDestroy, OnInit, ViewEncapsulation, inject } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { User, UserService } from '../service/user.service';
import { UserAuthorizedDevice, UserDeviceService } from '../service/user-device.service';
import { AlertService } from '@shared/service/alert.service';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { PermissionService } from '@features/security/services/permission.service';
import { FeatureFlagService, FeatureFlags } from '@shared/service/feature-flag.service';
import { MOBILE_DEVICE_RESTRICTION_PARAMETER_KEY, ParameterService } from '@features/parameters/parameter.service';
import { StaffMember, StaffPayrollApiService } from '@features/staff';
import { Subscription, catchError, firstValueFrom, of } from 'rxjs';

@Component({
  selector: 'app-user-details',
  templateUrl: './user-details.component.html',
  styleUrls: ['./user-details.component.scss'],
  encapsulation: ViewEncapsulation.None,
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, MatProgressSpinnerModule, NgxPermissionsModule, SharedComponentsModule],
})
export class UserDetailsComponent implements OnInit, OnDestroy {
  private readonly staffPayrollApi = inject(StaffPayrollApiService, { optional: true });

  userId?: number;
  user: User | null = null;
  linkedStaffMember: StaffMember | null = null;
  private staffLookup?: Subscription;
  isLoading = true;
  assignedPermissions: string[] = [];
  allPermissions: string[] = [];
  originalPermissions: string[] = [];
  savingPermissions = false;
  mobileDeviceManagementEnabled = false;
  mobileDeviceRestrictionParameterEnabled = false;
  authorizedDevices: UserAuthorizedDevice[] = [];
  loadingDevices = false;
  updatingDeviceRestriction = false;

  currentDate = new Date();
  private dateIntervalId?: ReturnType<typeof setInterval>;

  constructor(
    private userService: UserService,
    private permissionService: PermissionService,
    private route: ActivatedRoute,
    private router: Router,
    private alertService: AlertService,
    private tokenStorage: TokenStorageService,
    private featureFlagService: FeatureFlagService,
    private userDeviceService: UserDeviceService,
    private parameterService: ParameterService
  ) {
    this.tokenStorage.checkConnectedUser();
  }

  ngOnInit(): void {
    this.dateIntervalId = setInterval(() => {
      this.currentDate = new Date();
    }, 1000);

    this.route.params.subscribe(params => {
      this.userId = +params['id'];
      if (this.userId) {
        this.loadUserDetails(this.userId);
      }
    });
    this.loadAllPermissions();
    this.mobileDeviceManagementEnabled = this.featureFlagService.isFeatureEnabled(
      FeatureFlags.MobileDeviceManagement
    );
    if (this.mobileDeviceManagementEnabled) {
      this.loadMobileDeviceRestrictionParameter();
    }
  }

  ngOnDestroy(): void {
    this.staffLookup?.unsubscribe();
    if (this.dateIntervalId) {
      clearInterval(this.dateIntervalId);
    }
  }

  onCancel(): void {
    this.router.navigate(['/user/list']);
  }

  navigateToEdit(): void {
    this.router.navigate(['/user/add', this.userId]);
  }

  isUserActive(): boolean {
    return this.user?.state === 'ENABLED' || this.user?.active === true;
  }

  getStatusLabel(): string {
    return this.isUserActive() ? 'Actif' : 'Inactif';
  }

  getStaffStatusLabel(): string {
    switch (this.linkedStaffMember?.status) {
      case 'SUSPENDED':
        return 'Personnel suspendu (RG-05)';
      case 'EXITED':
        return 'Personnel sorti (RG-05)';
      case 'ON_LEAVE':
        return 'Personnel en congé';
      default:
        return 'Personnel actif';
    }
  }

  getStaffStatusClass(): string {
    switch (this.linkedStaffMember?.status) {
      case 'SUSPENDED':
      case 'ON_LEAVE':
        return 'chip-warn';
      case 'EXITED':
        return 'chip-inactive';
      default:
        return 'chip-active';
    }
  }

  private loadLinkedStaffMember(userId: number): void {
    this.staffLookup?.unsubscribe();
    this.linkedStaffMember = null;
    this.staffLookup = this.staffPayrollApi
      ?.findStaffByUserId(userId)
      .pipe(catchError(() => of(null)))
      .subscribe((member) => {
        this.linkedStaffMember = member;
      });
  }

  toggleActive(): void {
    if (!this.userId || !this.user) {
      return;
    }
    const active = this.isUserActive();
    const action = active ? 'désactiver' : 'activer';
    this.alertService.showConfirmation('Confirmation', `Voulez-vous vraiment ${action} cet utilisateur ?`)
      .then((result) => {
        if (!result) {
          return;
        }
        const request = active
          ? this.userService.deactivateUser(this.userId!)
          : this.userService.activateUser(this.userId!);
        request.subscribe({
          next: () => {
            this.alertService.showDefaultSucces(`Utilisateur ${active ? 'désactivé' : 'activé'} avec succès.`);
            this.loadUserDetails(this.userId!);
          },
          error: (err) => {
            this.alertService.showError(err?.error?.message || 'Erreur lors de l\'action.');
          }
        });
      });
  }

  loadUserDetails(userId: number): void {
    this.isLoading = true;
    this.loadLinkedStaffMember(userId);
    this.userService.getUserById(userId).subscribe({
      next: (res) => {
        this.user = res.data;
        if (this.user?.userPermissions) {
          this.assignedPermissions = this.user.userPermissions.map(
            (p: { name?: string; permission?: { name?: string } } | string) =>
              typeof p === 'string' ? p : (p.name || p.permission?.name || '')
          ).filter(Boolean);
        } else {
          this.assignedPermissions = [];
        }
        this.originalPermissions = [...this.assignedPermissions];
        this.isLoading = false;
        if (this.mobileDeviceManagementEnabled) {
          this.loadAuthorizedDevices(userId);
        }
      },
      error: (error) => {
        console.error('Erreur lors du chargement des détails de l\'utilisateur', error);
        const errorMessage = error?.error?.message || 'Erreur lors du chargement des détails de l\'utilisateur';
        this.alertService.showError(errorMessage);
        this.isLoading = false;
      }
    });
  }

  loadAllPermissions(): void {
    this.permissionService.getAllList().subscribe({
      next: (res) => {
        const rawPermissions = res.data ? res.data : (Array.isArray(res) ? res : []);
        this.allPermissions = rawPermissions.map((p: { name?: string } | string) =>
          typeof p === 'string' ? p : (p.name || '')
        ).filter(Boolean);
      },
      error: (err) => console.error('Erreur chargement permissions', err)
    });
  }

  onPermissionsChange(newPermissions: string[]): void {
    this.assignedPermissions = newPermissions;
  }

  savePermissions(): void {
    if (!this.userId || this.savingPermissions) {
      return;
    }

    const added = this.assignedPermissions.filter(p => !this.originalPermissions.includes(p));
    const removed = this.originalPermissions.filter(p => !this.assignedPermissions.includes(p));

    if (added.length === 0 && removed.length === 0) {
      this.alertService.showInfo('Aucune modification détectée');
      return;
    }

    this.savingPermissions = true;
    const tasks: Promise<unknown>[] = [];

    added.forEach(p => {
      tasks.push(firstValueFrom(this.userService.addPermission(this.userId!, p)));
    });
    removed.forEach(p => {
      tasks.push(firstValueFrom(this.userService.removePermission(this.userId!, p)));
    });

    Promise.all(tasks)
      .then(() => {
        this.alertService.showSuccess('Permissions mises à jour avec succès');
        this.loadUserDetails(this.userId!);
      })
      .catch(err => {
        console.error('Error updating permissions', err);
        this.alertService.showError('Erreur lors de la mise à jour des permissions');
        this.loadUserDetails(this.userId!);
      })
      .finally(() => {
        this.savingPermissions = false;
      });
  }

  loadMobileDeviceRestrictionParameter(): void {
    this.parameterService.getByKey(MOBILE_DEVICE_RESTRICTION_PARAMETER_KEY).subscribe({
      next: (parameter) => {
        this.mobileDeviceRestrictionParameterEnabled = parameter?.value === 'true';
      },
      error: () => {
        this.mobileDeviceRestrictionParameterEnabled = false;
      },
    });
  }

  loadAuthorizedDevices(userId: number): void {
    this.loadingDevices = true;
    this.userDeviceService.listDevices(userId).subscribe({
      next: (res) => {
        this.authorizedDevices = res.data || [];
        this.loadingDevices = false;
      },
      error: (err) => {
        console.error('Erreur chargement appareils', err);
        this.authorizedDevices = [];
        this.loadingDevices = false;
      },
    });
  }

  onDeviceRestrictionToggle(enabled: boolean): void {
    if (!this.userId || !this.mobileDeviceRestrictionParameterEnabled) {
      return;
    }
    this.updatingDeviceRestriction = true;
    this.userDeviceService.updateRestriction(this.userId, enabled).subscribe({
      next: () => {
        this.alertService.showDefaultSucces(
          enabled
            ? 'Restriction par appareil activée pour cet utilisateur.'
            : 'Restriction par appareil désactivée pour cet utilisateur.'
        );
        this.loadUserDetails(this.userId!);
        this.updatingDeviceRestriction = false;
      },
      error: (err) => {
        this.alertService.showError(err?.error?.message || 'Erreur lors de la mise à jour de la restriction.');
        this.updatingDeviceRestriction = false;
        this.loadUserDetails(this.userId!);
      },
    });
  }

  revokeDevice(device: UserAuthorizedDevice): void {
    if (!this.userId) {
      return;
    }
    this.alertService.showConfirmation(
      'Révoquer l\'appareil',
      `Voulez-vous révoquer l'appareil « ${device.deviceLabel || device.model || 'inconnu'} » ?`
    ).then((confirmed) => {
      if (!confirmed) {
        return;
      }
      this.userDeviceService.revokeDevice(this.userId!, device.id).subscribe({
        next: () => {
          this.alertService.showDefaultSucces('Appareil révoqué avec succès.');
          this.loadAuthorizedDevices(this.userId!);
        },
        error: (err) => {
          this.alertService.showError(err?.error?.message || 'Erreur lors de la révocation.');
        },
      });
    });
  }

  restoreDevice(device: UserAuthorizedDevice): void {
    if (!this.userId) {
      return;
    }
    this.userDeviceService.restoreDevice(this.userId!, device.id).subscribe({
      next: () => {
        this.alertService.showDefaultSucces('Appareil réactivé avec succès.');
        this.loadAuthorizedDevices(this.userId!);
      },
      error: (err) => {
        this.alertService.showError(err?.error?.message || 'Erreur lors de la réactivation.');
      },
    });
  }

  unlinkOAuth2Identity(): Promise<void> {
    if (!this.userId || !this.user?.oauth2Linked) {
      return Promise.resolve();
    }
    return this.alertService.showConfirmation(
      'Retirer le lien OAuth2',
      `Le compte « ${this.user.username} » ne sera plus lié à l'identité SSO actuelle. Une nouvelle connexion SSO recréera le lien. Continuer ?`
    ).then((confirmed) => {
      if (!confirmed) {
        return;
      }
      return firstValueFrom(this.userService.unlinkOAuth2Identity(this.userId!)).then(() => {
        this.alertService.showDefaultSucces('Lien OAuth2 retiré. Une nouvelle connexion SSO recréera la liaison.');
        this.loadUserDetails(this.userId!);
      }).catch((err) => {
        this.alertService.showError(err?.error?.message || 'Erreur lors du retrait du lien OAuth2.');
      });
    });
  }

  resetPassword(): void {
    if (!this.userId || !this.user) {
      return;
    }

    this.alertService.showPrompt({
      title: 'Réinitialiser le mot de passe',
      message: `Définissez un mot de passe temporaire pour <strong>${this.user.username}</strong>. L'utilisateur devra le changer à sa prochaine connexion.`,
      inputType: 'password',
      inputLabel: 'Mot de passe temporaire',
      inputPlaceholder: 'Au moins 6 caractères',
      minLength: 6,
      confirmButtonText: 'Réinitialiser',
      cancelButtonText: 'Annuler',
      validator: (value) =>
        !value || value.length < 6 ? 'Le mot de passe doit contenir au moins 6 caractères.' : null,
    }).then((temporaryPassword) => {
      if (!temporaryPassword) {
        return;
      }

      this.userService.resetPassword(this.userId!, temporaryPassword).subscribe({
        next: () => {
          this.alertService.showDefaultSucces(
            'Mot de passe réinitialisé. Communiquez le mot de passe temporaire à l\'utilisateur.'
          );
          this.loadUserDetails(this.userId!);
        },
        error: (err) => {
          this.alertService.showError(err?.error?.message || 'Erreur lors de la réinitialisation du mot de passe.');
        },
      });
    });
  }

  requirePasswordChange(): void {
    if (!this.userId || !this.user || this.user.mustChangePassword) {
      return;
    }

    this.alertService.showConfirmation(
      'Exiger le changement de mot de passe',
      `L'utilisateur « ${this.user.username} » devra changer son mot de passe à la prochaine connexion. Continuer ?`
    ).then((confirmed) => {
      if (!confirmed) {
        return;
      }

      this.userService.requirePasswordChange(this.userId!).subscribe({
        next: () => {
          this.alertService.showDefaultSucces(
            'Changement de mot de passe requis. L\'utilisateur sera redirigé à sa prochaine connexion.'
          );
          this.loadUserDetails(this.userId!);
        },
        error: (err) => {
          this.alertService.showError(err?.error?.message || 'Erreur lors de la mise à jour.');
        },
      });
    });
  }
}
