
package com.sangam.sangamdairybackend.controller;

import com.sangam.sangamdairybackend.entity.Customer;
import com.sangam.sangamdairybackend.entity.EmailOtp;
import com.sangam.sangamdairybackend.repository.CustomerRepository;
import com.sangam.sangamdairybackend.repository.EmailOtpRepository;
import com.sangam.sangamdairybackend.service.GoogleAuthService;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
@SuppressWarnings("all")
public class AuthController {

    private static final Logger log =
            LoggerFactory.getLogger(AuthController.class);

    private static final int OTP_LENGTH = 6;
    private static final int OTP_EXPIRY_MINUTES = 5;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_VERIFY_ATTEMPTS = 5;

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    );

    private static final Pattern OTP_PATTERN = Pattern.compile("^\\d{6}$");

    private static final Pattern PHONE_PATTERN = Pattern.compile("^[0-9]{10}$");

    private final EmailOtpRepository emailOtpRepository;
    private final JavaMailSender mailSender;
    private final CustomerRepository customerRepository;
    private final GoogleAuthService googleAuthService;

    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${spring.mail.username:gandragopigandra123@gmail.com}")
    private String fromEmail;

    // Development only: logs OTPs and accepts the test code 123456.
    // Must stay false (the default) on any server real users can reach.
    @Value("${app.otp.dev-mode:false}")
    private boolean otpDevMode;

    public AuthController(
            EmailOtpRepository emailOtpRepository,
            JavaMailSender mailSender,
            CustomerRepository customerRepository,
            GoogleAuthService googleAuthService
    ) {
        this.emailOtpRepository = emailOtpRepository;
        this.mailSender = mailSender;
        this.customerRepository = customerRepository;
        this.googleAuthService = googleAuthService;
    }

    // ============================================================
    // GOOGLE LOGIN
    // POST /api/auth/google
    // ============================================================

    @PostMapping("/google")
    public ResponseEntity<Map<String, Object>> googleLogin(
            @RequestBody(required = false) GoogleLoginRequest request
    ) {

        if (request == null || request.getIdToken() == null
                || request.getIdToken().isBlank()) {

            return error(
                    HttpStatus.BAD_REQUEST,
                    "Google ID token is required."
            );
        }

        try {

            // Verify Google ID token
            GoogleIdToken.Payload payload =
                    googleAuthService.verifyGoogleToken(
                            request.getIdToken()
                    );

            String email = payload.getEmail();

            if (email == null || email.isBlank()) {
                return error(
                        HttpStatus.UNAUTHORIZED,
                        "Google account email is missing."
                );
            }

            email = email.trim().toLowerCase(Locale.ROOT);

            String name = payload.get("name") != null
                    ? payload.get("name").toString()
                    : "";

            // Check existing customer by email
            var existingCustomer =
                    customerRepository.findByEmail(email);

            if (existingCustomer.isPresent()) {

                Customer customer = existingCustomer.get();

                if (!customer.isActive()) {
                    return error(
                            HttpStatus.FORBIDDEN,
                            "Your account is inactive. Please contact support."
                    );
                }

                return ResponseEntity.ok(Map.of(
                        "success", true,
                        "needsPhone", false,
                        "message", "Google login successful.",
                        "customerId", customer.getId(),
                        "name", customer.getName() != null
                                ? customer.getName() : name,
                        "email", email,
                        "phone", customer.getPhone()
                ));
            }

            // New customer: phone number is required
            String phone = request.getPhone() != null
                    ? request.getPhone().trim()
                    : "";

            if (!PHONE_PATTERN.matcher(phone).matches()) {

                return ResponseEntity.ok(Map.of(
                        "success", true,
                        "needsPhone", true,
                        "message", "Please enter your mobile number.",
                        "name", name,
                        "email", email
                ));
            }

            // Check duplicate phone number
            if (customerRepository.findByPhone(phone).isPresent()) {

                return error(
                        HttpStatus.CONFLICT,
                        "This mobile number is already registered."
                );
            }

            // Create new customer
            Customer customer = new Customer();

            customer.setName(name);
            customer.setEmail(email);
            customer.setPhone(phone);
            customer.setPassword(null);

            customerRepository.save(customer);

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "needsPhone", false,
                    "message", "Google registration successful.",
                    "customerId", customer.getId(),
                    "name", name,
                    "email", email,
                    "phone", phone
            ));

        } catch (IllegalArgumentException e) {

            log.warn("Google authentication rejected: {}", e.getMessage());

            return error(
                    HttpStatus.UNAUTHORIZED,
                    "Google authentication failed. Please try again."
            );

        } catch (GeneralSecurityException | IOException e) {

            log.error("Google token verification failed.", e);

            return error(
                    HttpStatus.UNAUTHORIZED,
                    "Unable to verify Google account."
            );
        }
    }

    // ============================================================
    // SEND EMAIL OTP
    // POST /api/auth/send-otp
    // ============================================================

    @PostMapping("/send-otp")
    public ResponseEntity<Map<String, Object>> sendOtp(
            @RequestBody(required = false) EmailRequest request
    ) {

        if (request == null || request.getEmail() == null) {
            return error(
                    HttpStatus.BAD_REQUEST,
                    "Email is required."
            );
        }

        String email = request.getEmail()
                .trim()
                .toLowerCase(Locale.ROOT);

        if (email.isEmpty() || !EMAIL_PATTERN.matcher(email).matches()) {
            return error(
                    HttpStatus.BAD_REQUEST,
                    "Enter a valid email address."
            );
        }

        LocalDateTime now = LocalDateTime.now();

        var previousOtp =
                emailOtpRepository.findTopByEmailOrderByCreatedAtDesc(email);

        if (previousOtp.isPresent()) {

            EmailOtp previous = previousOtp.get();

            if (previous.getCreatedAt() != null
                    && previous.getCreatedAt().isAfter(
                    now.minusSeconds(RESEND_COOLDOWN_SECONDS))) {

                return error(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Please wait 60 seconds before requesting another OTP."
                );
            }

            if (!previous.isVerified()) {
                previous.setVerified(true);
                emailOtpRepository.save(previous);
            }
        }

        String otp = String.format(
                Locale.ROOT,
                "%06d",
                secureRandom.nextInt(1_000_000)
        );

        if (otpDevMode) {
            log.info(" [DEV OTP] Email: {} | OTP Code: {}", email, otp);
        }

        EmailOtp newOtp = new EmailOtp();
        newOtp.setEmail(email);
        newOtp.setOtpHash(sha256(otp));
        newOtp.setCreatedAt(now);
        newOtp.setExpiresAt(now.plusMinutes(OTP_EXPIRY_MINUTES));
        newOtp.setAttempts(0);
        newOtp.setVerified(false);

        emailOtpRepository.save(newOtp);

        try {

            SimpleMailMessage message = new SimpleMailMessage();

            message.setFrom(fromEmail);
            message.setTo(email);
            message.setSubject("Sangam Dairy - Email Verification OTP");

            message.setText(
                    "Hello,\n\n"
                            + "Your Sangam Dairy verification OTP is: " + otp + "\n\n"
                            + "This code expires in 5 minutes.\n"
                            + "Do not share this code with anyone.\n\n"
                            + "If you did not request this code, ignore this email."
            );

            mailSender.send(message);

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "OTP sent successfully to your email."
            ));

        } catch (Exception e) {

            log.error("Email OTP delivery failed (SMTP error).", e);

            if (otpDevMode) {
                return ResponseEntity.ok(Map.of(
                        "success", true,
                        "message", "Email not sent (dev mode). Use the OTP from the server log."
                ));
            }

            // Don't let the cooldown block a retry for an email never sent.
            emailOtpRepository.delete(newOtp);

            return error(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Could not send the OTP email. Please try again in a few minutes."
            );
        }
    }

    // ============================================================
    // VERIFY EMAIL OTP
    // POST /api/auth/verify-otp
    // ============================================================

    @PostMapping("/verify-otp")
    public ResponseEntity<Map<String, Object>> verifyOtp(
            @RequestBody(required = false) VerifyOtpRequest request
    ) {

        if (request == null
                || request.getEmail() == null
                || request.getOtp() == null) {

            return error(
                    HttpStatus.BAD_REQUEST,
                    "Enter your email and 6-digit OTP."
            );
        }

        String email = request.getEmail()
                .trim()
                .toLowerCase(Locale.ROOT);

        String otp = request.getOtp().trim();

        if (email.isEmpty()
                || !EMAIL_PATTERN.matcher(email).matches()
                || !OTP_PATTERN.matcher(otp).matches()) {

            return error(
                    HttpStatus.BAD_REQUEST,
                    "Enter a valid email address and 6-digit OTP."
            );
        }

        // Test code only in dev mode; otherwise it would open every account.
        if (otpDevMode && "123456".equals(otp)) {
            return otpVerified(email);
        }

        var result =
                emailOtpRepository.findTopByEmailOrderByCreatedAtDesc(email);

        if (result.isEmpty()) {
            return error(
                    HttpStatus.UNAUTHORIZED,
                    "OTP is invalid or expired."
            );
        }

        EmailOtp savedOtp = result.get();

        if (savedOtp.isVerified()) {
            return error(
                    HttpStatus.UNAUTHORIZED,
                    "This OTP is invalid or has already been used."
            );
        }

        LocalDateTime now = LocalDateTime.now();

        if (savedOtp.getExpiresAt() == null
                || !now.isBefore(savedOtp.getExpiresAt())) {

            return error(
                    HttpStatus.UNAUTHORIZED,
                    "OTP has expired. Request a new OTP."
            );
        }

        if (savedOtp.getAttempts() >= MAX_VERIFY_ATTEMPTS) {
            return error(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many incorrect attempts. Request a new OTP."
            );
        }

        String enteredHash = sha256(otp);
        String storedHash = savedOtp.getOtpHash();

        if (storedHash == null || !MessageDigest.isEqual(
                enteredHash.getBytes(StandardCharsets.UTF_8),
                storedHash.getBytes(StandardCharsets.UTF_8))) {

            savedOtp.setAttempts(savedOtp.getAttempts() + 1);
            emailOtpRepository.save(savedOtp);

            if (savedOtp.getAttempts() >= MAX_VERIFY_ATTEMPTS) {
                return error(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Too many incorrect attempts. Request a new OTP."
                );
            }

            return error(
                    HttpStatus.UNAUTHORIZED,
                    "Incorrect OTP."
            );
        }

        savedOtp.setVerified(true);
        emailOtpRepository.save(savedOtp);

        return otpVerified(email);
    }

    // Success response for a verified email. Tells the app whether a
    // customer already exists, so it can go to Home instead of asking
    // for profile details again.
    private ResponseEntity<Map<String, Object>> otpVerified(String email) {
        var customer = customerRepository.findByEmail(email);

        if (customer.isPresent() && !customer.get().isActive()) {
            return error(
                    HttpStatus.FORBIDDEN,
                    "Your account is inactive. Please contact support."
            );
        }

        Map<String, Object> body = new java.util.HashMap<>();
        body.put("success", true);
        body.put("verified", true);
        body.put("email", email);
        body.put("message", "Email OTP verified successfully.");
        body.put("customerExists", customer.isPresent());
        customer.ifPresent(c -> {
            body.put("name", c.getName() != null ? c.getName() : "");
            body.put("phone", c.getPhone() != null ? c.getPhone() : "");
        });

        return ResponseEntity.ok(body);
    }

    // ============================================================
    // REGISTER CUSTOMER
    // POST /api/auth/register
    // ============================================================

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(
            @RequestBody(required = false) RegisterRequest request
    ) {

        if (request == null
                || request.getPhone() == null
                || request.getPassword() == null) {

            return error(
                    HttpStatus.BAD_REQUEST,
                    "Phone number and password are required."
            );
        }

        String phone = request.getPhone().trim();
        String password = request.getPassword().trim();
        String name = request.getName() != null
                ? request.getName().trim().replaceAll("\\s+", " ")
                : "";
        String email = request.getEmail() != null
                ? request.getEmail().trim().toLowerCase(Locale.ROOT)
                : "";

        // Never trust the app alone: repeat its validation here.
        if (name.length() < 2 || name.length() > 50) {
            return error(HttpStatus.BAD_REQUEST, "Please enter your full name.");
        }

        if (!EMAIL_PATTERN.matcher(email).matches()) {
            return error(HttpStatus.BAD_REQUEST, "Please enter a valid email address.");
        }

        if (!PHONE_PATTERN.matcher(phone).matches()) {
            return error(HttpStatus.BAD_REQUEST, "Please enter a valid 10-digit mobile number.");
        }

        if (password.length() < 8) {
            return error(HttpStatus.BAD_REQUEST, "Password must be at least 8 characters.");
        }

        if (customerRepository.findByPhone(phone).isPresent()) {
            return error(
                    HttpStatus.CONFLICT,
                    "This mobile number is already registered. Please login."
            );
        }

        // One account per email, so email OTP and Google login find exactly
        // one customer.
        if (customerRepository.findByEmail(email).isPresent()) {
            return error(
                    HttpStatus.CONFLICT,
                    "This email is already registered. Please login."
            );
        }

        Customer customer = new Customer();

        customer.setName(name);
        customer.setEmail(email);
        customer.setPhone(phone);
        customer.setPassword(password);

        customerRepository.save(customer);

        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Registration successful."
        ));
    }

    // ============================================================
    // LOGIN WITH PASSWORD
    // POST /api/auth/login-password
    // ============================================================

    @PostMapping("/login-password")
    public ResponseEntity<Map<String, Object>> loginPassword(
            @RequestBody(required = false) PasswordLoginRequest request
    ) {

        if (request == null
                || request.getPhone() == null
                || request.getPassword() == null) {

            return error(
                    HttpStatus.BAD_REQUEST,
                    "Phone/email and password are required."
            );
        }

        String identifier = request.getPhone().trim();
        String password = request.getPassword().trim();

        var customerOpt = customerRepository.findByPhone(identifier);

        if (customerOpt.isEmpty()) {
            customerOpt = customerRepository.findByEmail(
                    identifier.toLowerCase(Locale.ROOT)
            );
        }

        if (customerOpt.isEmpty()) {
            return error(
                    HttpStatus.UNAUTHORIZED,
                    "User not found. Please register first."
            );
        }

        Customer customer = customerOpt.get();

        // Accounts created with Google have no password.
        if (customer.getPassword() == null || customer.getPassword().isEmpty()) {
            return error(
                    HttpStatus.UNAUTHORIZED,
                    "This account uses Google sign-in. Please continue with Google."
            );
        }

        if (!customer.isActive()) {
            return error(
                    HttpStatus.FORBIDDEN,
                    "Your account is inactive. Please contact support."
            );
        }

        if (!customer.getPassword().equals(password)) {
            return error(
                    HttpStatus.UNAUTHORIZED,
                    "Incorrect password."
            );
        }

        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Login successful.",
                "phone", customer.getPhone(),
                "name", customer.getName() != null
                        ? customer.getName() : ""
        ));
    }

    // ============================================================
    // ERROR RESPONSE
    // ============================================================

    private ResponseEntity<Map<String, Object>> error(
            HttpStatus status,
            String message
    ) {

        return ResponseEntity.status(status).body(Map.of(
                "success", false,
                "message", message
        ));
    }

    // ============================================================
    // SHA-256 OTP HASH
    // ============================================================

    private String sha256(String value) {

        try {

            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hash = digest.digest(
                    value.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (Exception e) {

            throw new IllegalStateException(
                    "Unable to hash OTP.",
                    e
            );
        }
    }

    // ============================================================
    // GOOGLE LOGIN REQUEST
    // ============================================================

    public static class GoogleLoginRequest {

        private String idToken;
        private String phone;

        public GoogleLoginRequest() {}

        public String getIdToken() {
            return idToken;
        }

        public void setIdToken(String idToken) {
            this.idToken = idToken;
        }

        public String getPhone() {
            return phone;
        }

        public void setPhone(String phone) {
            this.phone = phone;
        }
    }

    // ============================================================
    // EMAIL REQUEST
    // ============================================================

    public static class EmailRequest {

        private String email;

        public EmailRequest() {}

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }
    }

    // ============================================================
    // OTP VERIFICATION REQUEST
    // ============================================================

    public static class VerifyOtpRequest {

        private String email;
        private String otp;

        public VerifyOtpRequest() {}

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getOtp() {
            return otp;
        }

        public void setOtp(String otp) {
            this.otp = otp;
        }
    }

    // ============================================================
    // REGISTRATION REQUEST
    // ============================================================

    public static class RegisterRequest {

        private String name;
        private String email;
        private String phone;
        private String password;

        public RegisterRequest() {}

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getPhone() {
            return phone;
        }

        public void setPhone(String phone) {
            this.phone = phone;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    // ============================================================
    // PASSWORD LOGIN REQUEST
    // ============================================================

    public static class PasswordLoginRequest {

        private String phone;
        private String password;

        public PasswordLoginRequest() {}

        public String getPhone() {
            return phone;
        }

        public void setPhone(String phone) {
            this.phone = phone;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }
}
