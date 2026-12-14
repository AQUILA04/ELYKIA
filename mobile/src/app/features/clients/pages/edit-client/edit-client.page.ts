import { Component, OnInit, OnDestroy, Optional } from '@angular/core';
import { FormBuilder, FormGroup, Validators, ValidatorFn, AbstractControl, ValidationErrors } from '@angular/forms';
import { Store } from '@ngrx/store';
import { BehaviorSubject, Observable, Subscription, Subject } from 'rxjs';
import { Locality } from 'src/app/models/locality.model';
import { selectAllLocalities, selectLocalityHasMore, selectLocalitiesLoading } from 'src/app/store/locality/locality.selectors';
import { Geolocation } from '@capacitor/geolocation';
import { Camera, CameraResultType } from '@capacitor/camera';
import * as ClientActions from 'src/app/store/client/client.actions';
import * as ClientSelectors from 'src/app/store/client/client.selectors';
import { AlertController, NavController, ToastController, IonInfiniteScroll } from '@ionic/angular';
import { Actions, ofType } from '@ngrx/effects';
import { take, filter, debounceTime, distinctUntilChanged, takeUntil } from 'rxjs/operators';
import { Filesystem, Directory } from '@capacitor/filesystem';
import * as LocalityActions from 'src/app/store/locality/locality.actions';
import { ActivatedRoute } from '@angular/router';
import { Client } from 'src/app/models/client.model';
import { selectAuthUser } from '../../../../store/auth/auth.selectors';
import { LoggerService } from '../../../../core/services/logger.service';
import { ClientService } from '../../../../core/services/client.service';
import * as AccountActions from 'src/app/store/account/account.actions';
import { selectAccountByClientId } from 'src/app/store/account/account.selectors';
import { ClientValidationRulesService } from '../../../../core/services/client-validation-rules.service';
import {
  ClientIdCardTypeRule,
  ClientValidationRules,
  DEFAULT_CLIENT_VALIDATION_RULES,
  collectMissingClientCriteria,
  isClientDormant,
  normalizeTogoPhone,
  validateClientBirthDate,
  validateClientCard,
  validateClientName,
  validateClientPhone,
  validateContactPerson,
} from '../../../../core/utils/client-validation.util';

export function ageValidator(minAge: number): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    if (!control.value) {
      return null;
    }
    const birthDate = new Date(control.value);
    const today = new Date();
    let age = today.getFullYear() - birthDate.getFullYear();
    const m = today.getMonth() - birthDate.getMonth();
    if (m < 0 || (m === 0 && today.getDate() < birthDate.getDate())) {
      age--;
    }
    return age >= minAge ? null : { 'minAge': true };
  };
}

@Component({
  selector: 'app-edit-client',
  templateUrl: './edit-client.page.html',
  styleUrls: ['./edit-client.page.scss'],
  standalone: false
})
export class EditClientPage implements OnInit, OnDestroy {

  clientForm: FormGroup;
  localities$!: Observable<Locality[]>;
  loadingLocalities$!: Observable<boolean>;
  hasMoreLocalities$!: Observable<boolean>;
  coordinates: { latitude: number, longitude: number } | null = null;
  manualGeolocation = false;
  isLocalityModalOpen = false;
  private searchSubject = new BehaviorSubject<string>('');

  private subscriptions: Subscription[] = [];
  private destroy$ = new Subject<void>();
  private currentUser$ = this.store.select(selectAuthUser);
  previewImage: string | null = null;
  photoToSave: any;
  cardPhotoToSave: any;
  private clientId!: string;
  private initialBalance: number = 0;
  private originalClient: Client | null = null;
  canEditName = true;
  isSyncedClient = false;
  isRenewMode = false;
  isSubmitting = false;
  validationRules: ClientValidationRules = DEFAULT_CLIENT_VALIDATION_RULES;

  constructor(
    private fb: FormBuilder,
    private store: Store,
    private alertController: AlertController,
    private navCtrl: NavController,
    private actions$: Actions,
    private log: LoggerService,
    private route: ActivatedRoute,
    private toastController: ToastController,
    private clientService: ClientService,
    @Optional() private validationRulesService?: ClientValidationRulesService
  ) {
    this.clientForm = this.fb.group({
      id: [''],
      firstname: ['', [Validators.required, (c: AbstractControl) => validateClientName(c.value, 'Le prénom') ? { invalidName: true } : null]],
      lastname: ['', [Validators.required, (c: AbstractControl) => validateClientName(c.value, 'Le nom') ? { invalidName: true } : null]],
      dateOfBirth: ['', [Validators.required, (c: AbstractControl) => validateClientBirthDate(c.value, this.validationRules) ? { minAge: true } : null]],
      occupation: ['', Validators.required],
      phone: ['', [Validators.required, (c: AbstractControl) => validateClientPhone(c.value, this.validationRules) ? { pattern: true } : null]],
      phoneVerifiedWithClient: [false],
      cardType: ['', Validators.required],
      cardID: ['', [Validators.required, (c: AbstractControl) => validateClientCard(this.clientForm?.get('cardType')?.value || 'CNI', c.value, this.validationRules) ? { invalidCard: true } : null]],
      address: ['', Validators.required],
      quarter: ['', Validators.required],
      contactPersonName: [''],
      contactPersonPhone: ['', [(c: AbstractControl) => c.value ? (validateContactPerson(this.clientForm?.get('contactPersonName')?.value, c.value, this.clientForm?.get('phone')?.value, this.validationRules) ? { invalidContactPhone: true } : null) : null]],
      contactPersonAddress: [''],
      latitude: [null, Validators.required],
      longitude: [null, Validators.required],
      profilPhoto: [null],
      cardPhoto: [null],
      balance: [{ value: 0, disabled: true }]
    });
  }

  get activeIdCardTypes(): ClientIdCardTypeRule[] {
    return (this.validationRules.idCardTypes || DEFAULT_CLIENT_VALIDATION_RULES.idCardTypes).filter(t => t.active);
  }

  get missingCriteria(): string[] {
    const raw = this.clientForm.getRawValue();
    const hasCardPhoto = !!(
      this.cardPhotoToSave?.dataUrl ||
      raw.cardPhoto ||
      this.originalClient?.cardPhoto ||
      this.originalClient?.cardPhotoUrl ||
      this.originalClient?.cardPhotoThumbUrl
    );
    return collectMissingClientCriteria(raw, this.validationRules, {
      hasCardPhoto,
      requirePhoneVerified: this.isRenewMode
    });
  }

  async ngOnInit() {
    if (this.validationRulesService) {
      this.validationRules = await this.validationRulesService.loadFromLocalCache();
      this.clientForm.updateValueAndValidity();
    }

    this.localities$ = this.store.select(selectAllLocalities);
    this.loadingLocalities$ = this.store.select(selectLocalitiesLoading);
    this.hasMoreLocalities$ = this.store.select(selectLocalityHasMore);

    // Initial load
    this.loadLocalities();

    // Search subscription
    this.searchSubject.pipe(
      debounceTime(300),
      distinctUntilChanged(),
      takeUntil(this.destroy$)
    ).subscribe(searchTerm => {
      this.loadLocalities(searchTerm);
    });

    this.clientId = this.route.snapshot.paramMap.get('id') || '';
    const modeParam = this.route.snapshot.queryParamMap.get('mode');
    this.isRenewMode = modeParam === 'renew';

    if (this.clientId) {
      this.store.dispatch(AccountActions.loadAccountByClientId({ clientId: this.clientId }));

      this.store.select(ClientSelectors.selectClientById(this.clientId)).pipe(
        filter(client => !!client),
        take(1)
      ).subscribe(async (client: any) => {
        this.originalClient = client;
        if (isClientDormant(client)) {
          this.isRenewMode = true;
        }
        this.isSyncedClient = !!(client.isSync && !client.isLocal);
        this.canEditName = await this.clientService.canEditClientName(this.clientId, this.isRenewMode);
        this.clientForm.patchValue({
          ...client,
          dateOfBirth: client.dateOfBirth ? String(client.dateOfBirth).substring(0, 10) : '',
          phoneVerifiedWithClient: this.isRenewMode ? false : Boolean(client.phoneVerifiedWithClient)
        });

        if (!this.canEditName) {
          this.clientForm.get('firstname')?.disable();
          this.clientForm.get('lastname')?.disable();
        }
        if (this.isSyncedClient) {
          this.clientForm.get('balance')?.disable();
        }
      });

      this.store.select(selectAccountByClientId(this.clientId)).pipe(
        filter(account => !!account),
        take(1)
      ).subscribe(account => {
        this.clientForm.patchValue({ balance: account.accountBalance });
        this.initialBalance = account.accountBalance;
        const synced = this.originalClient?.isSync && !this.originalClient?.isLocal;
        if (!synced) {
          this.clientForm.get('balance')?.enable();
        }
      });
    }

    this.subscriptions.push(
      this.actions$.pipe(
        ofType(ClientActions.updateClientSuccess),
        take(1)
      ).subscribe(() => {
        if (!this.isRenewMode) {
          this.presentToast('Client modifié avec succès.');
          this.navCtrl.navigateBack('/tabs/clients');
        }
      })
    );
  }

  loadLocalities(searchTerm: string = '') {
    const filters = searchTerm ? { searchQuery: searchTerm } : undefined;
    this.store.dispatch(LocalityActions.loadFirstPage({ pageSize: 20, filters }));
  }

  loadMoreLocalities(event: any) {
    this.store.dispatch(LocalityActions.loadNextPage({ filters: { searchQuery: this.searchSubject.value } }));

    this.loadingLocalities$.pipe(
      filter(loading => !loading),
      take(1)
    ).subscribe(() => {
      if (event && event.target) {
        (event.target as IonInfiniteScroll).complete();
      }
    });
  }

  ngOnDestroy() {
    this.subscriptions.forEach(sub => sub.unsubscribe());
    this.destroy$.next();
    this.destroy$.complete();
  }

  async onSubmit() {
    const missing = this.missingCriteria;
    if (this.clientForm.invalid || !this.originalClient || missing.length > 0 || this.isSubmitting) {
      Object.values(this.clientForm.controls).forEach(control => control.markAsTouched());
      if (missing.length > 0) {
        await this.presentToast(missing[0]);
      }
      return;
    }

    const formValue = this.clientForm.getRawValue();
    const firstname = this.canEditName ? formValue.firstname.trim() : this.originalClient.firstname;
    const lastname = this.canEditName ? formValue.lastname.trim() : this.originalClient.lastname;
    const normalizedPhone = normalizeTogoPhone(formValue.phone);
    const normalizedContactPhone = formValue.contactPersonPhone
      ? normalizeTogoPhone(formValue.contactPersonPhone)
      : '';

    let cardPhotoPath = formValue.cardPhoto || this.originalClient.cardPhoto;
    if (this.cardPhotoToSave?.dataUrl) {
      try {
        await Filesystem.mkdir({
          path: 'Pictures/Elykia/card_photos',
          directory: Directory.ExternalStorage,
          recursive: true
        });
      } catch {
        // dossier déjà présent
      }
      cardPhotoPath = `Pictures/Elykia/card_photos/card_renew_${Date.now()}.png`;
      const base64 = String(this.cardPhotoToSave.dataUrl).split(',')[1] || '';
      await Filesystem.writeFile({
        path: cardPhotoPath,
        data: base64,
        directory: Directory.ExternalStorage
      });
    }

    const updatedClient: Client = {
      ...this.originalClient,
      ...formValue,
      id: this.clientId,
      firstname,
      lastname,
      fullName: `${firstname} ${lastname}`,
      phone: normalizedPhone,
      cardID: (formValue.cardID || '').trim(),
      contactPersonPhone: normalizedContactPhone,
      cardPhoto: cardPhotoPath,
      phoneVerifiedWithClient: Boolean(formValue.phoneVerifiedWithClient),
      mll: (formValue.latitude && formValue.longitude) ? `https://www.google.com/maps/search/?api=1&query=${formValue.latitude},${formValue.longitude}` : this.originalClient.mll,
      isLocal: this.originalClient.isLocal,
      isSync: this.originalClient.isSync
    };

    delete (updatedClient as any).balance;

    if (this.isRenewMode) {
      this.isSubmitting = true;
      try {
        const renewed = await this.clientService.renewClient(updatedClient);
        this.store.dispatch(ClientActions.updateClientSuccess({ client: renewed }));
        await this.presentToast(
          renewed.pendingRenewal
            ? 'Client renouvelé localement — sera synchronisé en priorité.'
            : `Client renouvelé pour ${this.validationRules.activeCycleYear}.`
        );
        this.navCtrl.navigateBack('/tabs/clients');
      } catch (error: any) {
        await this.presentToast(error?.message || 'Échec du renouvellement client.');
      } finally {
        this.isSubmitting = false;
      }
      return;
    }

    // Update balance only if it changed (clients locaux uniquement)
    if (!this.isSyncedClient && formValue.balance !== this.initialBalance) {
      this.store.dispatch(ClientActions.updateClientBalance({
        clientId: this.clientId,
        balance: formValue.balance
      }));
    }

    // Update client info
    this.store.dispatch(ClientActions.updateClient({ client: updatedClient }));
  }

  resetForm() {
    this.clientForm.reset();
    this.coordinates = null;
  }

  async getGeolocation() {
    try {
      const coordinates = await Geolocation.getCurrentPosition();
      this.clientForm.patchValue({
        latitude: coordinates.coords.latitude,
        longitude: coordinates.coords.longitude
      });
      this.coordinates = coordinates.coords;
    } catch (error) {
      console.error('Error getting location', error);
    }
  }

  async takePicture() {
    const image = await Camera.getPhoto({
      quality: 50,
      width: 800,
      height: 800,
      allowEditing: false,
      resultType: CameraResultType.Uri
    });

    if (image.path) {
      const file = await Filesystem.readFile({ path: image.path });
      const newFileName = `Pictures/Elykia/client_photos/${new Date().getTime()}.jpeg`;

      // Create directory if it doesn't exist (optional but good practice)
      try {
        await Filesystem.mkdir({
          path: 'Pictures/Elykia/client_photos',
          directory: Directory.ExternalStorage,
          recursive: true
        });
      } catch (e) {
        // Ignore if exists
      }

      await Filesystem.writeFile({
        path: newFileName,
        data: file.data,
        directory: Directory.ExternalStorage
      });

      this.clientForm.patchValue({ profilPhoto: newFileName });
      this.previewImage = `data:image/jpeg;base64,${file.data}`;
    }
  }

  async takeCardPicture() {
    const image = await Camera.getPhoto({
      quality: 50,
      width: 800,
      height: 800,
      allowEditing: false,
      resultType: CameraResultType.Uri
    });

    if (image.path) {
      const file = await Filesystem.readFile({ path: image.path });
      const newFileName = `Pictures/Elykia/card_photos/card_${new Date().getTime()}.jpeg`;

      // Create directory if it doesn't exist
      try {
        await Filesystem.mkdir({
          path: 'Pictures/Elykia/card_photos',
          directory: Directory.ExternalStorage,
          recursive: true
        });
      } catch (e) {
        // Ignore if exists
      }

      await Filesystem.writeFile({
        path: newFileName,
        data: file.data,
        directory: Directory.ExternalStorage
      });

      this.clientForm.patchValue({ cardPhoto: newFileName });
    }
  }

  async presentToast(message: string) {
    const toast = await this.toastController.create({
      message,
      duration: 2000
    });
    toast.present();
  }

  openLocalityModal() {
    this.isLocalityModalOpen = true;
  }

  closeLocalityModal() {
    this.isLocalityModalOpen = false;
  }

  onSearch(event: any) {
    this.searchSubject.next(event.target.value);
  }

  selectLocality(locality: Locality) {
    this.clientForm.get('quarter')?.setValue(locality.name);
    this.closeLocalityModal();
  }

}
