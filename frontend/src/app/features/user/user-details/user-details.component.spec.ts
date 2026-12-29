import type { MockedObject } from "vitest";
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, Router } from '@angular/router';
import { of } from 'rxjs';
import { UserDetailsComponent } from './user-details.component';
import { UserService } from '../service/user.service';
import { UserDeviceService } from '../service/user-device.service';
import { AlertService } from '@shared/service/alert.service';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { PermissionService } from '@features/security/services/permission.service';
import { FeatureFlagService, FeatureFlags } from '@shared/service/feature-flag.service';
import { StaffPayrollApiService } from '@features/staff';
import { ParameterService } from '@features/parameters/parameter.service';

describe('UserDetailsComponent', () => {
    let component: UserDetailsComponent;
    const findStaffByUserId = vi.fn();
    let fixture: ComponentFixture<UserDetailsComponent>;
    let featureFlagService: MockedObject<Pick<FeatureFlagService, 'isFeatureEnabled'>>;

    beforeEach(async () => {
        findStaffByUserId.mockReset().mockReturnValue(of({ userId: 1, matricule: 'EMP-1', status: 'ACTIVE' }));
        featureFlagService = {
            isFeatureEnabled: vi.fn().mockName("FeatureFlagService.isFeatureEnabled")
        };
        featureFlagService.isFeatureEnabled.mockReturnValue(false);

        const userService = {
            getUserById: vi.fn().mockName("UserService.getUserById"),
            unlinkOAuth2Identity: vi.fn().mockName("UserService.unlinkOAuth2Identity")
        };
        userService.getUserById.mockReturnValue(of({ data: { id: 1, username: 'test', userPermissions: [], oauth2Linked: true } }));
        userService.unlinkOAuth2Identity.mockReturnValue(of({}));
        const permissionService = {
            getAllList: vi.fn().mockName("PermissionService.getAllList")
        };
        permissionService.getAllList.mockReturnValue(of({ data: [] }));

        await TestBed.configureTestingModule({
      imports: [UserDetailsComponent],
            
            schemas: [NO_ERRORS_SCHEMA],
            providers: [
                { provide: UserService, useValue: userService },
                { provide: StaffPayrollApiService, useValue: { findStaffByUserId } },
                { provide: UserDeviceService, useValue: {
                        listDevices: vi.fn().mockName("UserDeviceService.listDevices")
                    } },
                { provide: AlertService, useValue: {
                        showError: vi.fn().mockName("AlertService.showError"),
                        showDefaultSucces: vi.fn().mockName("AlertService.showDefaultSucces"),
                        showConfirmation: vi.fn().mockName("AlertService.showConfirmation").mockResolvedValue(true),
                        showPrompt: vi.fn().mockName("AlertService.showPrompt")
                    } },
                { provide: TokenStorageService, useValue: {
                        checkConnectedUser: vi.fn().mockName("TokenStorageService.checkConnectedUser")
                    } },
                { provide: PermissionService, useValue: permissionService },
                { provide: FeatureFlagService, useValue: featureFlagService },
                { provide: ParameterService, useValue: {
                        getByKey: vi.fn().mockName("ParameterService.getByKey")
                    } },
                { provide: Router, useValue: {
                        navigate: vi.fn().mockName("Router.navigate")
                    } },
                {
                    provide: ActivatedRoute,
                    useValue: { params: of({ id: '1' }) },
                },
            ],
        }).compileComponents();

        fixture = TestBed.createComponent(UserDetailsComponent);
        component = fixture.componentInstance;
    });

    it('should create', () => {
        fixture.detectChanges();
        expect(component).toBeTruthy();
    });

    it('should hide mobile devices section when feature flag is disabled', () => {
        featureFlagService.isFeatureEnabled.mockImplementation((flag: FeatureFlags) => flag !== FeatureFlags.MobileDeviceManagement);
        fixture.detectChanges();
        expect(component.mobileDeviceManagementEnabled).toBe(false);
    });

    it('should replace the staff badge when another user is loaded', () => {
        fixture.detectChanges();
        expect(findStaffByUserId).toHaveBeenCalledWith(1);
        expect(component.linkedStaffMember?.matricule).toBe('EMP-1');

        findStaffByUserId.mockReturnValue(of(null));
        component.loadUserDetails(2);
        expect(component.linkedStaffMember).toBeNull();
    });

    it('asks the API to remove the OAuth2 link from the user form', async () => {
        fixture.detectChanges();
        const userService = TestBed.inject(UserService) as unknown as {
            unlinkOAuth2Identity: ReturnType<typeof vi.fn>;
            getUserById: ReturnType<typeof vi.fn>;
        };
        await component.unlinkOAuth2Identity();
        expect(userService.unlinkOAuth2Identity).toHaveBeenCalledWith(1);
        expect(userService.getUserById).toHaveBeenCalledTimes(2);
    });
});
