package com.ward.hospital.service;

import com.ward.hospital.i18n.I18n;
import com.ward.hospital.domain.AccountInvitation;
import com.ward.hospital.domain.Doctor;
import com.ward.hospital.domain.Patient;
import com.ward.hospital.domain.Role;
import com.ward.hospital.domain.Specialization;
import com.ward.hospital.domain.User;
import com.ward.hospital.dto.auth.AccountInvitationRequest;
import com.ward.hospital.dto.auth.AccountInvitationResponse;
import com.ward.hospital.dto.auth.IinLookupResponse;
import com.ward.hospital.dto.auth.IinLookupResponse.Status;
import com.ward.hospital.dto.auth.InvitedRegistrationRequest;
import com.ward.hospital.dto.auth.RegistrationRequest;
import com.ward.hospital.exception.BusinessRuleException;
import com.ward.hospital.exception.ConflictException;
import com.ward.hospital.exception.ForbiddenOperationException;
import com.ward.hospital.exception.NotFoundException;
import com.ward.hospital.repository.AccountInvitationRepository;
import com.ward.hospital.repository.DoctorRepository;
import com.ward.hospital.repository.PatientRepository;
import com.ward.hospital.repository.SpecializationRepository;
import com.ward.hospital.repository.UserRepository;
import com.ward.hospital.security.UserPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

@Service
public class RegistrationService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int INVITATION_VALID_DAYS = 7;

    private final UserRepository userRepository;
    private final PatientRepository patientRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccountInvitationRepository invitationRepository;
    private final DoctorRepository doctorRepository;
    private final SpecializationRepository specializationRepository;

    public RegistrationService(UserRepository userRepository,
                               PatientRepository patientRepository,
                               PasswordEncoder passwordEncoder,
                               AccountInvitationRepository invitationRepository,
                               DoctorRepository doctorRepository,
                               SpecializationRepository specializationRepository) {
        this.userRepository = userRepository;
        this.patientRepository = patientRepository;
        this.passwordEncoder = passwordEncoder;
        this.invitationRepository = invitationRepository;
        this.doctorRepository = doctorRepository;
        this.specializationRepository = specializationRepository;
    }

    /** Tells whether the clinic already keeps a card with this IIN. */
    @Transactional(readOnly = true)
    public IinLookupResponse lookup(String iin) {
        return new IinLookupResponse(patientRepository.findByIin(iin)
                .map(patient -> patient.getUser() == null ? Status.CARD_FOUND : Status.REGISTERED)
                .orElse(Status.NEW));
    }

    @Transactional
    public UserPrincipal register(RegistrationRequest request) {
        String iin = request.iin().trim();
        String username = normalize(request.username()) == null ? iin : request.username().trim();

        Patient card = patientRepository.findByIin(iin).orElse(null);
        if (card != null && card.getUser() != null) {
            throw new ConflictException("Пациент с таким ИИН уже зарегистрирован");
        }
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new ConflictException("Пользователь с таким логином уже существует");
        }
        if (card != null && !confirmsIdentity(card, request)) {
            throw new BusinessRuleException("Карта с этим ИИН есть в клинике, но фамилия и телефон или email "
                    + "с ней не совпадают. Обратитесь в регистратуру");
        }

        Patient patient = card != null ? card : new Patient(iin, request.firstName().trim(),
                request.lastName().trim(), request.birthDate(), request.gender(), request.phone().trim(),
                request.email().trim(), request.address());
        if (card == null || normalize(request.middleName()) != null) {
            patient.setMiddleName(normalize(request.middleName()));
        }
        patient.setPhone(request.phone().trim());
        patient.setEmail(request.email().trim());
        if (request.structuredAddress().isComplete()) {
            patient.applyAddress(request.structuredAddress());
        } else {
            patient.setAddress(request.address().trim());
        }
        patient.setPreferredLang(I18n.lang());

        User user = userRepository.save(new User(username, passwordEncoder.encode(request.password()),
                patient.getFullName(), Role.PATIENT));
        patient.setUser(user);
        patientRepository.save(patient);
        return UserPrincipal.from(user, null, patient.getId());
    }

    @Transactional
    public AccountInvitationResponse createInvitation(AccountInvitationRequest request, UserPrincipal actor) {
        if (actor.getRole() != Role.ADMIN) {
            throw new ForbiddenOperationException("Только администратор может создавать приглашения");
        }
        if (request.role() == Role.PATIENT) {
            throw new BusinessRuleException("Пациентам не требуется приглашение");
        }

        String firstName = null;
        String lastName = null;
        String middleName = null;
        String email = null;
        String phone = null;
        String office = null;
        String bio = null;
        Specialization specialization = null;
        String fullName;

        if (request.role() == Role.DOCTOR) {
            firstName = requireValue(request.firstName(), "Укажите имя врача");
            lastName = requireValue(request.lastName(), "Укажите фамилию врача");
            middleName = normalize(request.middleName());
            email = requireValue(request.email(), "Укажите email врача").toLowerCase(Locale.ROOT);
            phone = requireValue(request.phone(), "Укажите телефон врача");
            office = requireValue(request.office(), "Укажите кабинет врача");
            bio = normalize(request.bio());
            if (request.specializationId() == null) {
                throw new BusinessRuleException("Выберите специализацию врача");
            }
            if (doctorRepository.existsByEmailIgnoreCase(email)) {
                throw new ConflictException("Врач с таким email уже существует");
            }
            specialization = specializationRepository.findById(request.specializationId())
                    .orElseThrow(() -> new BusinessRuleException("Выберите существующую специализацию"));
            if (!specialization.isActive()) {
                throw new BusinessRuleException("Выбранная специализация отключена");
            }
            fullName = middleName == null
                    ? lastName + " " + firstName
                    : lastName + " " + firstName + " " + middleName;
            if (fullName.length() > 120) {
                throw new BusinessRuleException("ФИО врача не должно превышать 120 символов");
            }
        } else {
            fullName = requireValue(request.fullName(), "Укажите имя сотрудника");
        }

        String code = newInvitationCode();
        LocalDateTime expiresAt = LocalDateTime.now().plusDays(INVITATION_VALID_DAYS);
        User creator = userRepository.findById(actor.getId())
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
        invitationRepository.save(new AccountInvitation(
                request.role(), hashInvitationCode(code), fullName, firstName, lastName, middleName,
                email, phone, office, bio, specialization, expiresAt, creator));
        return new AccountInvitationResponse(code, request.role(), expiresAt);
    }

    @Transactional
    public UserPrincipal registerWithInvitation(InvitedRegistrationRequest request) {
        if (request.role() == Role.PATIENT) {
            throw new BusinessRuleException("Для регистрации пациента приглашение не требуется");
        }
        AccountInvitation invitation = invitationRepository
                .findByTokenHashForUpdate(hashInvitationCode(request.invitationCode().trim()))
                .orElseThrow(() -> new BusinessRuleException("Код приглашения недействителен или истёк"));
        LocalDateTime now = LocalDateTime.now();
        if (invitation.getUsedAt() != null || !now.isBefore(invitation.getExpiresAt())
                || invitation.getRole() != request.role()) {
            throw new BusinessRuleException("Код приглашения недействителен или истёк");
        }

        String username = request.username().trim();
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new ConflictException("Пользователь с таким логином уже существует");
        }

        User user = userRepository.save(new User(username, passwordEncoder.encode(request.password()),
                invitation.getFullName(), invitation.getRole()));
        Long doctorId = null;
        if (invitation.getRole() == Role.DOCTOR) {
            if (doctorRepository.existsByEmailIgnoreCase(invitation.getEmail())) {
                throw new ConflictException("Врач с таким email уже существует");
            }
            Specialization specialization = invitation.getSpecialization();
            if (specialization == null || !specialization.isActive()) {
                throw new BusinessRuleException("Специализация врача недоступна");
            }
            Doctor doctor = new Doctor(user, specialization, invitation.getFirstName(),
                    invitation.getLastName(), invitation.getEmail(), invitation.getPhone(),
                    invitation.getOffice());
            doctor.setMiddleName(invitation.getMiddleName());
            doctor.setBio(invitation.getBio());
            doctor.setActive(true);
            doctorId = doctorRepository.save(doctor).getId();
        }

        invitation.markUsed(now);
        invitationRepository.save(invitation);
        return UserPrincipal.from(user, doctorId);
    }

    private String newInvitationCode() {
        byte[] random = new byte[32];
        SECURE_RANDOM.nextBytes(random);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(random);
    }

    private String hashInvitationCode(String code) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(code.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private String requireValue(String value, String message) {
        String normalized = normalize(value);
        if (normalized == null) {
            throw new BusinessRuleException(message);
        }
        return normalized;
    }

    /**
     * An IIN alone is not a secret, so an existing card is handed over only when
     * the surname and at least one contact match what the clinic has on file.
     */
    private boolean confirmsIdentity(Patient card, RegistrationRequest request) {
        boolean sameSurname = card.getLastName().trim().equalsIgnoreCase(request.lastName().trim());
        boolean samePhone = digits(card.getPhone()).equals(digits(request.phone()));
        boolean sameEmail = card.getEmail() != null && card.getEmail().trim().equalsIgnoreCase(request.email().trim());
        return sameSurname && (samePhone || sameEmail);
    }

    /** Last ten digits: +7 and 8 prefixes mean the same number. */
    private String digits(String phone) {
        String value = phone.replaceAll("\\D", "");
        return value.length() > 10 ? value.substring(value.length() - 10) : value;
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
