package com.optimize.elykia.organization.domain;

import com.optimize.common.entities.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "staff_member")
@Getter
@Setter
public class StaffMember extends BaseEntity<String> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "matricule", nullable = false, unique = true, length = 40)
    private String matricule;

    @Column(name = "promoter_id", unique = true)
    private Long promoterId;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "agency_id")
    private Long agencyId;

    @Column(name = "first_name", nullable = false, length = 120)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = 120)
    private String lastName;

    @Column(name = "full_name", nullable = false, length = 255)
    private String fullName;

    @Column(name = "gender", length = 20)
    private String gender;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Column(name = "phone_number", length = 40)
    private String phoneNumber;

    @Column(name = "secondary_phone", length = 40)
    private String secondaryPhone;

    @Column(name = "email", length = 150)
    private String email;

    @Column(name = "address", length = 300)
    private String address;

    @Column(name = "national_id_type", length = 40)
    private String nationalIdType;

    @Column(name = "national_id_number", length = 80)
    private String nationalIdNumber;

    @Column(name = "emergency_contact_name", length = 150)
    private String emergencyContactName;

    @Column(name = "emergency_contact_phone", length = 40)
    private String emergencyContactPhone;

    @Column(name = "photo_object_key", length = 255)
    private String photoObjectKey;

    @Column(name = "job_role_code", nullable = false, length = 40)
    private String jobRoleCode = "COMMERCIAL";

    @Column(name = "hire_date")
    private LocalDate hireDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private StaffStatus status = StaffStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_payment_mode", nullable = false, length = 30)
    private StaffPaymentMode preferredPaymentMode = StaffPaymentMode.CASH;

    @Column(name = "mobile_money_number", length = 40)
    private String mobileMoneyNumber;

    @Column(name = "mobile_money_provider", length = 40)
    private String mobileMoneyProvider;

    @Column(name = "bank_account_iban", length = 80)
    private String bankAccountIban;

    @Column(name = "bank_name", length = 120)
    private String bankName;

    @Column(name = "suspended_at")
    private LocalDateTime suspendedAt;

    @Column(name = "suspension_reason", length = 500)
    private String suspensionReason;

    @Column(name = "exited_at")
    private LocalDate exitedAt;

    @Column(name = "exit_reason", length = 500)
    private String exitReason;

    @Column(name = "notes", length = 1000)
    private String notes;
}
