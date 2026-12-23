import { CommonModule } from '@angular/common';
import { Component, ElementRef, OnDestroy, OnInit, ViewChild, ViewEncapsulation } from '@angular/core';
import { AbstractControl, FormBuilder, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { MatIconModule } from '@angular/material/icon';
import { NgSelectModule } from '@ng-select/ng-select';
import { ClientService } from '../service/client.service';
import {
  ClientIdCardTypeRule,
  ClientValidationRules,
  DEFAULT_CLIENT_VALIDATION_RULES,
  collectMissingClientCriteria,
  normalizeTogoPhone,
  validateClientBirthDate,
  validateClientCard,
  validateClientName,
  validateClientPhone,
  validateContactPerson,
} from '../service/client-validation.util';
import { LocalityService, Locality } from '@features/locality/service/locality.service';
import { AccountService } from '@features/account/service/account.service';
import { AlertService } from '@shared/service/alert.service';
import { NgxSpinnerService } from 'ngx-spinner';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { ParameterService } from '@features/parameters/parameter.service';
import { AuthService } from '@features/auth/service/auth.service';
import { UserService } from '@features/user/service/user.service';
import { UserProfile } from '@shared/models/user-profile.enum';
import { NgxPermissionsService } from 'ngx-permissions';
import { CollectorAssignmentPermissions } from '@shared/constants/collector-assignment-permission.constant';

@Component({
  selector: 'app-client-add',
  templateUrl: './client-add.component.html',
  styleUrls: ['./client-add.component.scss'],
  encapsulation: ViewEncapsulation.None,
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    RouterModule,
    MatIconModule,
    NgSelectModule,
  ],
})
export class ClientAddComponent implements OnInit, OnDestroy {
  @ViewChild('webcamVideo') webcamVideo?: ElementRef<HTMLVideoElement>;

  clientForm!: FormGroup;
  localities: Locality[] = [];
  isLoading = false;
  agents: any[] = [];
  today: string | number | Date | undefined = new Date();
  clientId?: number;
  isRenewMode = false;
  validationRules: ClientValidationRules = DEFAULT_CLIENT_VALIDATION_RULES;

  idDocBase64: string | null = null;
  hasExistingIdDoc = false;
  profilePhotoBase64: string | null = null;
  fileError = false;

  // Webcam capture pour photo de pièce d'identité (RG-29)
  webcamOpen = false;
  private mediaStream: MediaStream | null = null;

  coordinates: { latitude: number; longitude: number } | null = null;
  manualGeolocation = false;

  accountNumber = '';
  isAccountSectionVisible = false;

  isPromoter = false;
  currentUser: any;
  canAssignClientCollector = false;

  constructor(
    private formBuilder: FormBuilder,
    private clientService: ClientService,
    private localityService: LocalityService,
    private router: Router,
    private route: ActivatedRoute,
    private alertService: AlertService,
    private spinner: NgxSpinnerService,
    private tokenStorage: TokenStorageService,
    private accountService: AccountService,
    private parameterService: ParameterService,
    private authService: AuthService,
    private userService: UserService,
    private permissionsService: NgxPermissionsService
  ) {
    this.tokenStorage.checkConnectedUser();
  }

  get activeIdCardTypes(): ClientIdCardTypeRule[] {
    const types = this.validationRules?.idCardTypes?.length
      ? this.validationRules.idCardTypes
      : (DEFAULT_CLIENT_VALIDATION_RULES?.idCardTypes ?? []);
    return types.filter(t => t.active);
  }

  get missingCriteria(): string[] {
    if (!this.clientForm) return [];
    const raw = this.clientForm.getRawValue();
    return collectMissingClientCriteria(raw, this.validationRules, {
      hasCardPhoto: !!(this.idDocBase64 || this.hasExistingIdDoc),
      requirePhoneVerified: this.isRenewMode,
    });
  }

  ngOnInit(): void {
    if (!this.validationRules?.idCardTypes?.length) {
      this.validationRules = DEFAULT_CLIENT_VALIDATION_RULES;
    }
    this.currentUser = this.authService.getCurrentUser();
    this.isPromoter = this.userService.hasProfile(UserProfile.PROMOTER);
    this.isRenewMode = this.route.snapshot.data?.['mode'] === 'renew';

    void this.permissionsService.hasPermission(CollectorAssignmentPermissions.Client).then(has => {
      this.canAssignClientCollector = has;
      this.applyCollectorFieldAccess();
    });

    this.initForm();
    this.loadValidationRules();
    this.loadLocalities();
    this.loadAgents();
    this.loadAgencyCollector();

    this.route.params.subscribe(params => {
      this.clientId = +params['id'];
      if (this.clientId) {
        this.loadClient(this.clientId);
      } else {
        this.isAccountSectionVisible = true;
        this.initAccountForm();

        if (this.isPromoter) {
          this.clientForm.patchValue({
            collector: this.currentUser.username,
            tontineCollector: this.currentUser.username
          });
          this.clientForm.get('collector')?.disable();
          this.clientForm.get('tontineCollector')?.disable();
        }
      }
    });
  }

  ngOnDestroy(): void {
    this.stopWebcam();
  }

  loadValidationRules(): void {
    this.clientService.getValidationRules().subscribe({
      next: (rules) => {
        if (rules?.idCardTypes?.length) {
          this.validationRules = rules;
          this.clientForm.updateValueAndValidity();
        }
      },
      error: () => {
        // Repli silencieux sur DEFAULT_CLIENT_VALIDATION_RULES
      }
    });
  }

  initForm(): void {
    this.clientForm = this.formBuilder.group({
      firstname: ['', [Validators.required, (c: AbstractControl) => validateClientName(c.value, 'Le prénom') ? { invalidName: true } : null]],
      lastname: ['', [Validators.required, (c: AbstractControl) => validateClientName(c.value, 'Le nom') ? { invalidName: true } : null]],
      address: ['', Validators.required],
      phone: ['', [Validators.required, (c: AbstractControl) => validateClientPhone(c.value, this.validationRules) ? { pattern: true } : null]],
      phoneVerifiedWithClient: [true],
      cardID: ['', [Validators.required, (c: AbstractControl) => validateClientCard(this.clientForm?.get('cardType')?.value || 'CNI', c.value, this.validationRules) ? { invalidCard: true } : null]],
      cardType: ['', Validators.required],
      dateOfBirth: ['', [Validators.required, (c: AbstractControl) => validateClientBirthDate(c.value, this.validationRules) ? { minAge: true } : null]],
      contactPersonName: [''],
      contactPersonPhone: ['', [(c: AbstractControl) => c.value ? (validateContactPerson(this.clientForm?.get('contactPersonName')?.value, c.value, this.clientForm?.get('phone')?.value, this.validationRules) ? { invalidContactPhone: true } : null) : null]],
      contactPersonAddress: [''],
      occupation: ['', Validators.required],
      quarter: ['', Validators.required],
      collector: ['', Validators.required],
      tontineCollector: ['', Validators.required],
      agencyCollector: [{ value: '', disabled: true }, Validators.required],
      clientType: ['CLIENT', Validators.required],
      latitude: [null],
      longitude: [null]
    });
  }

  initAccountForm(): void {
    this.clientForm.addControl('accountNumber', this.formBuilder.control({ value: '', disabled: true }));
    this.clientForm.addControl('accountBalance', this.formBuilder.control('0', []));
    this.generateAccountNumber();
  }

  generateAccountNumber(): void {
    this.spinner.show();
    this.accountService.getTotalAccount().subscribe(
      (totalAccounts) => {
        this.spinner.hide();
        const nextAccountNumber = (totalAccounts + 1).toString().padStart(4, '0');
        this.accountNumber = `002102${nextAccountNumber}`;
        this.clientForm.patchValue({ accountNumber: this.accountNumber });
      },
      (error) => {
        this.spinner.hide();
        console.error('Erreur lors de la récupération du nombre de comptes', error);
        this.alertService.showError('Impossible de générer le numéro de compte.');
      }
    );
  }

  loadAgents(): void {
    this.clientService.getAgents().subscribe(
      data => {
        this.agents = data;
      },
      error => {
        console.error('Erreur lors du chargement des agents', error);
        this.alertService.showError('Erreur lors du chargement des agents');
      }
    );
  }

  loadAgencyCollector(): void {
    this.parameterService.getByKey('AGENCY_COLLECTOR').subscribe({
      next: (param) => {
        if (param && param.value) {
          this.clientForm.patchValue({ agencyCollector: param.value });
        }
      },
      error: (err) => {
        console.error('Erreur lors du chargement du paramètre AGENCY_COLLECTOR', err);
      }
    });
  }

  loadLocalities(): void {
    this.localityService.getLocalities(0, 10000, 'id,desc').subscribe(
      data => {
        this.localities = data.data.content;
      },
      error => {
        console.error('Erreur lors du chargement des localités', error);
        this.alertService.showError('Erreur lors du chargement des localités');
      }
    );
  }

  loadClient(clientId: number): void {
    this.clientService.getClient(clientId).subscribe(
      res => {
        const client = res.data;
        if (client.activationStatus === 'DORMANT' || client.activationStatus === 'ARCHIVED') {
          this.isRenewMode = true;
        }
        this.hasExistingIdDoc = !!(client.iddoc || client.cardPhotoUrl || client.cardPhotoThumbUrl);
        this.clientForm.patchValue({
          firstname: client.firstname,
          lastname: client.lastname,
          address: client.address,
          phone: client.phone,
          phoneVerifiedWithClient: this.isRenewMode ? false : Boolean(client.phoneVerifiedWithClient),
          cardID: client.cardID,
          cardType: client.cardType,
          contactPersonName: client.contactPersonName,
          occupation: client.occupation,
          contactPersonPhone: client.contactPersonPhone,
          contactPersonAddress: client.contactPersonAddress,
          collector: client.collector || '',
          tontineCollector: client.tontineCollector || '',
          agencyCollector: client.agencyCollector || '',
          quarter: client.quarter,
          clientType: client.clientType || 'CLIENT',
          dateOfBirth: client.dateOfBirth ? new Date(client.dateOfBirth).toISOString().substring(0, 10) : '',
          latitude: client.latitude,
          longitude: client.longitude
        });
        this.profilePhotoBase64 = client.profilPhoto || null;
        this.idDocBase64 = client.iddoc || null;

        if (this.isPromoter) {
          this.clientForm.get('collector')?.disable();
          this.clientForm.get('tontineCollector')?.disable();
        } else {
          this.applyCollectorFieldAccess();
        }
      },
      error => {
        console.error('Erreur lors du chargement du client', error);
        this.alertService.showError('Erreur lors du chargement du client');
      }
    );
  }

  searchLocality = (term: string, item: Locality) => {
    return item.name.toLowerCase().includes(term.toLowerCase());
  };

  searchAgent = (term: string, item: any) => {
    return item.username.toLowerCase().includes(term.toLowerCase());
  };

  private applyCollectorFieldAccess(): void {
    if (!this.clientId || this.isPromoter) {
      return;
    }
    if (this.canAssignClientCollector) {
      this.clientForm.get('collector')?.enable();
      this.clientForm.get('tontineCollector')?.enable();
    } else {
      this.clientForm.get('collector')?.disable();
      this.clientForm.get('tontineCollector')?.disable();
    }
  }

  onSubmit(): void {
    const missing = this.missingCriteria;
    if (this.clientForm.invalid || this.fileError || missing.length > 0) {
      Object.values(this.clientForm.controls).forEach(c => c.markAsTouched());
      if (missing.length > 0) {
        this.alertService.showWarning(missing[0]);
      }
      return;
    }

    this.spinner.show();
    this.isLoading = true;
    const raw = this.clientForm.getRawValue();
    const normalizedPhone = normalizeTogoPhone(raw.phone);
    const normalizedContactPhone = raw.contactPersonPhone ? normalizeTogoPhone(raw.contactPersonPhone) : '';

    if (this.isRenewMode && this.clientId) {
      const renewPayload = {
        firstname: raw.firstname.trim(),
        lastname: raw.lastname.trim(),
        address: raw.address.trim(),
        phone: normalizedPhone,
        cardID: (raw.cardID || '').trim(),
        cardType: raw.cardType,
        dateOfBirth: raw.dateOfBirth,
        quarter: raw.quarter,
        occupation: raw.occupation.trim(),
        contactPersonName: raw.contactPersonName || '',
        contactPersonPhone: normalizedContactPhone,
        contactPersonAddress: raw.contactPersonAddress || '',
        latitude: raw.latitude,
        longitude: raw.longitude,
        collector: raw.collector || '',
        tontineCollector: raw.tontineCollector || '',
        phoneVerifiedWithClient: Boolean(raw.phoneVerifiedWithClient),
        profilPhoto: this.profilePhotoBase64 || null,
        cardPhoto: this.idDocBase64 || null,
        source: 'WEB',
      };
      this.clientService.renewClient(this.clientId, renewPayload).subscribe({
        next: (resp) => {
          this.spinner.hide();
          this.isLoading = false;
          if (resp.statusCode === 200) {
            this.alertService.toastSuccess(`Client renouvelé pour le cycle ${this.validationRules.activeCycleYear}.`);
            this.router.navigate(['/client/details', this.clientId]);
          } else {
            this.alertService.showError(resp.message || 'Erreur lors du renouvellement du client.');
          }
        },
        error: (err) => {
          this.spinner.hide();
          this.isLoading = false;
          this.alertService.showError(err?.error?.message || err?.message || 'Erreur lors du renouvellement du client.');
        },
      });
      return;
    }

    const formData: any = {
      ...raw,
      phone: normalizedPhone,
      cardID: (raw.cardID || '').trim(),
      contactPersonPhone: normalizedContactPhone,
      phoneVerifiedWithClient: Boolean(raw.phoneVerifiedWithClient),
      source: 'WEB',
      IDDoc: this.idDocBase64 || null,
      iddoc: this.idDocBase64 || null,
      profilPhoto: this.profilePhotoBase64 || null,
    };

    if (this.clientId) {
      this.clientService.updateClient(this.clientId, formData).subscribe(
        (resp) => {
          this.spinner.hide();
          this.isLoading = false;
          if (resp.statusCode == 200) {
            this.alertService.toastSuccess('Client mis à jour avec succès');
            this.router.navigate(['/client/list']);
          } else {
            this.alertService.showError('Erreur lors de la mise à jour du client : ' + resp.message);
          }
        },
        error => {
          this.spinner.hide();
          this.isLoading = false;
          this.alertService.showError(error?.error?.message || 'Erreur lors de la mise à jour du client : ' + error.message);
        }
      );
    } else {
      this.clientService.addClient(formData).subscribe(
        (resp: any) => {
          if (resp.statusCode == 200) {
            const createdClientId = resp.data.id;
            const accountData = {
              accountNumber: this.accountNumber,
              clientId: createdClientId,
              accountBalance: this.clientForm.get('accountBalance')?.value
            };

            this.accountService.addAccount(accountData).subscribe(
              () => {
                this.spinner.hide();
                this.alertService.showSuccess('Client et Compte créés avec succès');
                this.isLoading = false;
                this.router.navigate(['/client/list']);
              },
              (accountError) => {
                this.spinner.hide();
                this.alertService.showError('Client créé mais erreur lors de la création du compte : ' + (accountError?.error?.message || accountError.message));
                this.isLoading = false;
                this.router.navigate(['/client/list']);
              }
            );
          } else {
            this.spinner.hide();
            this.alertService.showError(resp?.message || "Erreur lors de l'ajout du nouveau client");
            this.isLoading = false;
          }
        },
        error => {
          this.spinner.hide();
          this.alertService.showError(error?.error?.message || "Erreur lors de l'ajout du nouveau client");
          this.isLoading = false;
        }
      );
    }
  }

  async startWebcam(): Promise<void> {
    if (!navigator.mediaDevices?.getUserMedia) {
      this.alertService.showWarning('La webcam n’est pas disponible sur ce navigateur. Utilisez le dépôt de fichier.');
      return;
    }
    try {
      this.mediaStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
      this.webcamOpen = true;
      setTimeout(() => {
        const video = this.webcamVideo?.nativeElement;
        if (video && this.mediaStream) {
          video.srcObject = this.mediaStream;
          void video.play();
        }
      }, 0);
    } catch {
      this.alertService.showError("Impossible d'accéder à la webcam. Vérifiez les permissions du navigateur.");
    }
  }

  captureWebcamPhoto(): void {
    const video = this.webcamVideo?.nativeElement;
    if (!video) return;
    const canvas = document.createElement('canvas');
    canvas.width = video.videoWidth || 640;
    canvas.height = video.videoHeight || 480;
    const ctx = canvas.getContext('2d');
    if (ctx) {
      ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
      this.idDocBase64 = canvas.toDataURL('image/jpeg', 0.85);
      this.fileError = false;
      this.alertService.toastSuccess("Photo de la pièce d'identité capturée.");
    }
    this.stopWebcam();
  }

  stopWebcam(): void {
    if (this.mediaStream) {
      this.mediaStream.getTracks().forEach(t => t.stop());
      this.mediaStream = null;
    }
    this.webcamOpen = false;
  }

  onIdDocSelected(event: any): void {
    const file: File = event.target.files[0];
    if (file) {
      const allowedExtensions = ['pdf', 'jpeg', 'jpg', 'png'];
      const fileExtension = file.name.split('.').pop()?.toLowerCase();
      if (!allowedExtensions.includes(fileExtension!)) {
        this.alertService.showError('Seuls les formats PDF, JPEG et PNG sont autorisés.');
        event.target.value = '';
        return;
      }
      this.convertFileToBase64(file, 'idDoc');
    }
  }

  clearProfilePhoto(): void {
    this.profilePhotoBase64 = null;
    const input = document.getElementById('profilePhotoInput') as HTMLInputElement | null;
    if (input) {
      input.value = '';
    }
  }

  onProfilePhotoSelected(event: any): void {
    const file: File = event.target.files[0];
    if (file) {
      const allowedExtensions = ['jpeg', 'jpg', 'png'];
      const fileExtension = file.name.split('.').pop()?.toLowerCase();
      if (!allowedExtensions.includes(fileExtension!)) {
        this.alertService.showError('Seuls les formats JPEG et PNG sont autorisés pour la photo de profil.');
        event.target.value = '';
        return;
      }
      this.convertFileToBase64(file, 'profilePhoto');
    }
  }

  convertFileToBase64(file: File, type: 'idDoc' | 'profilePhoto'): void {
    const reader = new FileReader();
    reader.readAsDataURL(file);
    reader.onload = () => {
      if (type === 'idDoc') {
        this.idDocBase64 = reader.result?.toString() || null;
      } else {
        this.profilePhotoBase64 = reader.result?.toString() || null;
      }
    };
    reader.onerror = error => {
      console.error('Erreur lors de la lecture du fichier', error);
      this.fileError = true;
      this.alertService.showError('Erreur lors de la lecture du fichier');
    };
  }

  getGeolocation(): void {
    if (navigator.geolocation) {
      this.spinner.show();
      navigator.geolocation.getCurrentPosition(
        (position) => {
          this.spinner.hide();
          this.coordinates = {
            latitude: position.coords.latitude,
            longitude: position.coords.longitude
          };
          this.clientForm.patchValue({
            latitude: this.coordinates.latitude,
            longitude: this.coordinates.longitude
          });
          this.alertService.showSuccess('Position GPS obtenue avec succès !');
        },
        (error) => {
          this.spinner.hide();
          console.error('Erreur de géolocalisation:', error);
          this.alertService.showError(`Erreur de géolocalisation : ${error.message}`);
        }
      );
    } else {
      this.alertService.showError("La géolocalisation n'est pas supportée par ce navigateur.");
    }
  }

  onCancel(): void {
    if (this.isRenewMode && this.clientId) {
      this.router.navigate(['/client/details', this.clientId]);
    } else {
      this.router.navigate(['/client/list']);
    }
  }
}
