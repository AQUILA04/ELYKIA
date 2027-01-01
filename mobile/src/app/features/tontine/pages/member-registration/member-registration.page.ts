import { canEnrolTontineMember } from '../../../../core/utils/tontine-delivery-status.util';
import { Component, OnInit, OnDestroy, inject } from '@angular/core';
import { AbstractControl, FormBuilder, FormGroup, ValidationErrors, Validators } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { NavController, ModalController, AlertController, LoadingController } from '@ionic/angular';
import { Store } from '@ngrx/store';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';

import { TontineMemberRepository } from 'src/app/core/repositories/tontine-member.repository';
import { ClientRepository } from 'src/app/core/repositories/client.repository';
import { TontineWriteService } from 'src/app/core/services/tontine-write.service';
import { HybridSyncUiService } from 'src/app/core/services/hybrid-sync-ui.service';
import { OnlineWriteError, WriteErrorKind } from 'src/app/core/services/online-first-write.types';
import { ClientSelectorModalComponent } from 'src/app/shared/components/client-selector-modal/client-selector-modal.component';
import { Client } from 'src/app/models/client.model';
import { TontineMember } from 'src/app/models/tontine.model';
import { selectTontineSession } from 'src/app/store/tontine/tontine.selectors';
import { selectAuthUser } from 'src/app/store/auth/auth.selectors';
import { loadTontineMembers } from 'src/app/store/tontine/tontine.actions';
import { DailyConsentGuardService } from 'src/app/features/daily-consent/daily-consent-guard.service';
import { DailyConsentStateService } from 'src/app/core/daily-consent/daily-consent-state.service';

import { isOfferOpen, MemberPack, PackSlot, packSlots, totalDailyStake, withSlotChoices } from '../../member-packs';
import { LocalTontinePack, TontinePackRepository } from '../../../../core/repositories/tontine-pack.repository';
import { PrintingService } from 'src/app/core/services/printing.service';

const MIN_DAILY_STAKE = 100;

import { packShortfall } from '../../my-packs';
@Component({
    selector: 'app-member-registration',
    templateUrl: './member-registration.page.html',
    styleUrls: ['./member-registration.page.scss'],
    standalone: false
})
export class MemberRegistrationPage implements OnInit, OnDestroy {
    registrationForm!: FormGroup;
    selectedClient: Client | null = null;
    isEditMode = false;
    memberId: string | null = null;
    private destroy$ = new Subject<void>();
    private sessionId: string | null = null;
    private session: { name?: string; status?: string; endDate?: string } | null = null;
    private commercialUsername: string | null = null;
    private initialAmount: number | null = null;
    showUpdateScope = false;
    staffFee = 0;
    feeConfirmed = false;

    frequencyOptions = [
        { value: 'DAILY', label: 'Quotidien' },
        { value: 'WEEKLY', label: 'Hebdomadaire' },
        { value: 'MONTHLY', label: 'Mensuel' }
    ];

    updateScopeOptions = [
        { value: 'CURRENT_AND_FUTURE', label: 'Mois en cours et futurs' },
        { value: 'FUTURE_ONLY', label: 'Mois futurs uniquement' },
        { value: 'GLOBAL', label: 'Rétroactif (Tout recalculer)' }
    ];

    offers: LocalTontinePack[] = [];
    selectedPacks: MemberPack[] = [];
    private sessionEndDate: string | null = null;
    private sessionYear?: string;
    private readonly packRepo = inject(TontinePackRepository);

    constructor(
        private fb: FormBuilder,
        private navCtrl: NavController,
        private modalCtrl: ModalController,
        private alertCtrl: AlertController,
        private loadingCtrl: LoadingController,
        private store: Store,
        private route: ActivatedRoute,
        private tontineMemberRepo: TontineMemberRepository,
        private clientRepo: ClientRepository,
        private tontineWriteService: TontineWriteService,
        private hybridSyncUiService: HybridSyncUiService,
        private dailyConsentGuard: DailyConsentGuardService,
        private dailyConsentState: DailyConsentStateService,
        private printingService: PrintingService
    ) {
        this.initializeForm();
    }

    async ngOnInit() {
        // Get current session
        this.store.select(selectTontineSession)
            .pipe(takeUntil(this.destroy$))
            .subscribe(session => {
                if (session) {
                    this.session = session;
                    this.sessionId = session.id;
                    void this.loadOffers(session.id);
                    this.staffFee = Number(session.membershipFeeStaff ?? 0);
                    this.sessionEndDate = session.endDate ?? null;
                    this.sessionYear = session.year ? String(session.year) : undefined;
                }
            });

        // Get current user
        this.store.select(selectAuthUser)
            .pipe(takeUntil(this.destroy$))
            .subscribe(user => {
                if (user) {
                    this.commercialUsername = user.username;
                }
            });

        this.route.queryParams.subscribe(async params => {
            if (params['memberId']) {
                this.memberId = params['memberId'];
                this.isEditMode = true;
                await this.loadMemberData();
            }
        });

        // Monitor amount changes to show/hide update scope
        this.registrationForm.get('amount')?.valueChanges
            .pipe(takeUntil(this.destroy$))
            .subscribe(newAmount => {
                if (this.isEditMode && this.initialAmount !== null && newAmount !== this.initialAmount) {
                    this.showUpdateScope = true;
                    this.registrationForm.get('updateScope')?.setValidators(Validators.required);
                } else {
                    this.showUpdateScope = false;
                    this.registrationForm.get('updateScope')?.clearValidators();
                    this.registrationForm.get('updateScope')?.setValue('CURRENT_AND_FUTURE'); // Default
                }
                this.registrationForm.get('updateScope')?.updateValueAndValidity();
            });
    }

    private async loadMemberData() {
        if (!this.memberId) return;

        const loading = await this.loadingCtrl.create({
            message: 'Chargement...'
        });
        await loading.present();

        try {
            // Using findById from BaseRepository
            const member = await this.tontineMemberRepo.findById(this.memberId);

            if (member) {
                this.initialAmount = member.amount || 0;
                this.registrationForm.patchValue({
                    frequency: member.frequency,
                    amount: member.amount,
                    notes: member.notes
                });

                // Load client details
                if (member.clientId) {
                    const client = await this.clientRepo.findById(member.clientId);
                    if (client) {
                        this.selectedClient = client;
                    }
                }
            }
        } catch (error) {
            console.error('Error loading member:', error);
            this.alertCtrl.create({
                header: 'Erreur',
                message: 'Impossible de charger les informations du membre.',
                buttons: ['OK'],
                cssClass: 'elyk-alert'
            }).then(a => a.present());
            this.navCtrl.back();
        } finally {
            loading.dismiss();
        }
    }

    ngOnDestroy() {
        this.destroy$.next();
        this.destroy$.complete();
    }

    private initializeForm() {
        this.registrationForm = this.fb.group({
            frequency: ['DAILY', Validators.required],
            amount: [null, [Validators.required,
                (control: AbstractControl) => this.validateDailyStake(control.value)]],
            notes: [''],
            updateScope: ['CURRENT_AND_FUTURE']
        });
    }

    /** 100 FCFA par jour au minimum ; une ancienne mise inchangée reste acceptée. */
    private validateDailyStake(value: unknown): ValidationErrors | null {
        if (value === null || value === undefined || value === '') return null;
        if (this.isEditMode && Number(value) === this.initialAmount) return null;
        return Number(value) >= MIN_DAILY_STAKE ? null : { minStake: true };
    }

    private async loadOffers(sessionId: string): Promise<void> {
        const today = new Date().toISOString().substring(0, 10);
        const offers = await this.packRepo.listPublished(sessionId);
        this.offers = offers.filter(offer => isOfferOpen(offer, today));
        this.selectedPacks = [];
    }

    isPackSelected(offer: LocalTontinePack): boolean {
        return this.selectedPacks.some(pack => pack.packUid === String(offer.id));
    }

    slotsOf(offer: LocalTontinePack): PackSlot[] {
        const chosen = this.selectedPacks.find(pack => pack.packUid === String(offer.id));
        return packSlots(offer.items ?? [], chosen?.choices);
    }

    onPackChoices(offer: LocalTontinePack, selected: Record<string, string>): void {
        this.selectedPacks = this.selectedPacks.map(pack => pack.packUid === String(offer.id)
            ? withSlotChoices(pack, this.slotsOf(offer), selected)
            : pack);
    }

    togglePack(offer: LocalTontinePack): void {
        const uid = String(offer.id);
        this.selectedPacks = this.isPackSelected(offer)
            ? this.selectedPacks.filter(pack => pack.packUid !== uid)
            : [...this.selectedPacks, {
                packUid: uid,
                packServerId: offer.serverId ?? null,
                name: offer.name,
                dailyStake: Number(offer.associatedDailyStake)
            }];
        if (this.selectedPacks.length > 0) {
            this.registrationForm.get('amount')?.setValue(totalDailyStake(this.selectedPacks));
        }
    }

    async selectClient() {
        const modal = await this.modalCtrl.create({
            component: ClientSelectorModalComponent,
            componentProps: {
                filterByTontineCollector: this.commercialUsername
            }
        });

        await modal.present();

        const { data } = await modal.onWillDismiss();
        if (data && data.client) {
            this.selectedClient = data.client;
        }
    }

    removeClient() {
        this.selectedClient = null;
    }

    getClientDisplayName(): string {
        if (!this.selectedClient) return '';
        return this.selectedClient.fullName ||
            `${this.selectedClient.firstname || ''} ${this.selectedClient.lastname || ''}`.trim();
    }

    getClientInfo(): string {
        if (!this.selectedClient) return '';
        const parts = [this.selectedClient.phone, this.selectedClient.quarter].filter(Boolean);
        return parts.join(' • ');
    }


    /** RG-28 : adhésion tardive, on affiche ce que les mises restantes ne couvriront pas. */
    shortfall(offer: LocalTontinePack): number {
        if (this.isEditMode) return 0;
        return packShortfall(Number(offer.packPrice), Number(offer.associatedDailyStake), this.sessionEndDate, new Date());
    }

    private membershipReceipt() {
        const chosen = this.selectedPacks.map(pack => this.offers.find(o => String(o.id) === pack.packUid));
        return {
            date: new Date().toLocaleDateString('fr-FR'),
            session: this.sessionYear,
            memberName: this.getClientDisplayName(),
            memberPhone: this.selectedClient?.phone,
            commercial: this.commercialUsername ?? '',
            dailyStake: Number(this.registrationForm.value.amount),
            packs: this.selectedPacks.map((pack, i) => ({ name: pack.name, price: chosen[i]?.packPrice })),
            savings: chosen.reduce((total, offer) => total + Number(offer?.discountAmount ?? 0), 0),
            membershipFee: this.staffFee
        };
    }

    private packFields(): Partial<TontineMember> {
        if (this.selectedPacks.length === 0) return {};
        return {
            tontinePackId: this.selectedPacks[0].packServerId ?? null,
            formulaType: 'PACK',
            packName: this.selectedPacks[0].name,
            packsJson: JSON.stringify(this.selectedPacks)
        };
    }

    async onSubmit() {
        if (!this.selectedClient) {
            const alert = await this.alertCtrl.create({
                header: 'Client requis',
                message: 'Veuillez sélectionner un client pour continuer.',
                buttons: ['OK'],
                cssClass: 'elyk-alert'
            });
            await alert.present();
            return;
        }

        if (this.registrationForm.invalid) {
            this.registrationForm.markAllAsTouched();
            return;
        }

        if (!this.sessionId || !this.commercialUsername) {
            const alert = await this.alertCtrl.create({
                header: 'Erreur',
                message: 'Session ou utilisateur non trouvé. Veuillez réessayer.',
                buttons: ['OK'],
                cssClass: 'elyk-alert'
            });
            await alert.present();
            return;
        }

        // Refus sur place : hors ligne, le serveur ne le dirait qu'après encaissement, à la synchronisation.
        if (!this.isEditMode && this.session && !canEnrolTontineMember(this.session)) {
            const alert = await this.alertCtrl.create({
                header: 'Session terminée',
                message: `La session « ${this.session.name ?? ''} » n'accepte plus d'inscription.`,
                buttons: ['OK'],
                cssClass: 'elyk-alert'
            });
            await alert.present();
            return;
        }

        const loading = await this.loadingCtrl.create({
            message: 'Enregistrement en cours...'
        });

        try {
            // Check if client is already registered in this session
            // Skip this check in edit mode since the client is already associated with this member
            if (!this.isEditMode) {
                const clientExists = await this.tontineMemberRepo.checkClientExists(
                    this.sessionId,
                    this.selectedClient.id
                );

                if (clientExists) {
                    const alert = await this.alertCtrl.create({
                        header: 'Client déjà enregistré',
                        message: `${this.getClientDisplayName()} est déjà membre de cette session de tontine. Un client ne peut être enregistré qu'une seule fois par session.`,
                        buttons: ['OK'],
                        cssClass: 'elyk-alert'
                    });
                    await alert.present();
                    return;
                }

                // Consentement journalier avant tout loader bloquant
                await this.dailyConsentGuard.requireDailyConsent();
            }

            if (!this.isEditMode && this.staffFee > 0 && !this.feeConfirmed) {
                const alert = await this.alertCtrl.create({
                    header: "Droit d'entrée",
                    message: "Confirmez l'encaissement du droit d'entrée de " + this.staffFee + " FCFA.",
                    buttons: ['OK'],
                    cssClass: 'elyk-alert'
                });
                await alert.present();
                return;
            }

            await loading.present();

            const formValue = this.registrationForm.value;

            if (this.isEditMode && this.memberId) {
                const updatedMember: TontineMember = {
                    ...await this.tontineMemberRepo.findById(this.memberId) as TontineMember,
                    frequency: formValue.frequency,
                    amount: formValue.amount,
                    notes: formValue.notes || null,
                    updateScope: this.showUpdateScope ? formValue.updateScope : null,
                    id: this.memberId
                };

                await loading.dismiss();
                await this.saveMember((forceOffline) => this.tontineWriteService.updateMember(updatedMember, forceOffline));
                return;
            }

            const newMember: TontineMember = {
                id: this.generateUuid(),
                tontineSessionId: this.sessionId,
                clientId: this.selectedClient.id,
                commercialUsername: this.commercialUsername,
                totalContribution: 0,
                deliveryStatus: 'PENDING',
                registrationDate: new Date().toISOString(),
                isLocal: true,
                isSync: false,
                frequency: formValue.frequency,
                amount: formValue.amount,
                membershipFeeAmount: this.staffFee,
                membershipFeeSource: 'STAFF',
                membershipFeeConfirmed: this.staffFee > 0 ? this.feeConfirmed : false,
                notes: formValue.notes || null,
                operationConsentCode: this.dailyConsentState.getActiveConsentCode() ?? undefined,
                ...this.packFields()
            };

            await loading.dismiss();
            await this.saveMember((forceOffline) => this.tontineWriteService.registerMember(newMember, forceOffline));

        } catch (error) {
            if (await this.loadingCtrl.getTop()) {
                await loading.dismiss();
            }
            console.error('Error saving tontine member:', error);

            const alert = await this.alertCtrl.create({
                header: 'Erreur',
                message: error instanceof Error ? error.message : 'Une erreur est survenue lors de l\'enregistrement. Veuillez réessayer.',
                buttons: ['OK'],
                cssClass: 'elyk-alert'
            });
            await alert.present();
        }
    }

    private async saveMember(
        saveFn: (forceOffline?: boolean) => Promise<TontineMember>,
        forceOffline = false
    ): Promise<void> {
        try {
            await saveFn(forceOffline);

            this.store.dispatch(loadTontineMembers({ sessionId: this.sessionId! }));

            const alert = await this.alertCtrl.create({
                header: 'Succès',
                message: this.isEditMode
                    ? 'Le membre a été modifié avec succès.'
                    : 'Le membre a été enregistré avec succès.',
                buttons: [
                    ...(this.isEditMode ? [] : [{
                        text: 'Imprimer le reçu',
                        handler: () => {
                            void this.printingService.printTontineMembershipReceipt(this.membershipReceipt())
                                .finally(() => this.navCtrl.back());
                        }
                    }]),
                    {
                        text: 'OK',
                        handler: () => {
                            this.navCtrl.back();
                        }
                    }
                ],
                cssClass: 'elyk-alert'
            });
            await alert.present();
        } catch (error) {
            if (error instanceof OnlineWriteError && error.kind === WriteErrorKind.BUSINESS) {
                const saveOffline = await this.hybridSyncUiService.promptOfflineFallback(error.message);
                if (saveOffline) {
                    await this.saveMember(saveFn, true);
                    return;
                }
            }
            throw error;
        }
    }

    goBack() {
        this.navCtrl.back();
    }

    private generateUuid(): string {
        return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function (c) {
            const r = Math.random() * 16 | 0;
            const v = c === 'x' ? r : (r & 0x3 | 0x8);
            return v.toString(16);
        });
    }
}
