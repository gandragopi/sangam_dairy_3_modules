
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:shared_preferences/shared_preferences.dart';
import '../../services/auth_api_service.dart';

import '../home/home_screen.dart';

// ============================================================
// GLOBAL COLORS
// ============================================================

const Color primaryGreen = Color(0xFF0866D5);
const Color darkGreen = Color(0xFF123B82);
const Color lightGreen = Color(0xFFEAF4FF);
const Color cream = Color(0xFFEAF6FF);
const Color orange = Color(0xFFFFA916);
const Color textGrey = Color(0xFF69736B);

// ============================================================
// SIGNUP SCREEN
// ============================================================

class SignupScreen extends StatefulWidget {
  const SignupScreen({super.key});

  @override
  State<SignupScreen> createState() => _SignupScreenState();
}

// ============================================================
// SIGNUP STATE
// ============================================================

class _SignupScreenState extends State<SignupScreen> {
  // ============================================================
  // LOGO
  // ============================================================

  static const String sangamLogo =
      'assets/images/sangam_logo.png';

  // ============================================================
  // CONTROLLERS
  // ============================================================

  final TextEditingController _nameController =
  TextEditingController();

  final TextEditingController _emailController =
  TextEditingController();

  final TextEditingController _mobileController =
  TextEditingController();

  final TextEditingController _passwordController =
  TextEditingController();

  final TextEditingController _confirmPasswordController =
  TextEditingController();

  // ============================================================
  // FOCUS NODES
  // ============================================================

  final FocusNode _nameFocusNode = FocusNode();

  final FocusNode _emailFocusNode = FocusNode();

  final FocusNode _mobileFocusNode = FocusNode();

  final FocusNode _passwordFocusNode = FocusNode();

  final FocusNode _confirmPasswordFocusNode = FocusNode();

  // ============================================================
  // STATE
  // ============================================================

  bool _obscurePassword = true;

  bool _obscureConfirmPassword = true;

  bool _isLoading = false;

  bool _acceptedTerms = false;

  // ============================================================
  // INIT

  // ============================================================

  @override
  void initState() {
    super.initState();

    _passwordController.addListener(_onPasswordChanged);
  }

  // ============================================================
  // PASSWORD LISTENER
  // ============================================================

  void _onPasswordChanged() {
    if (!mounted) {
      return;
    }

    setState(() {});
  }

  // ============================================================
  // PASSWORD STRENGTH
  // ============================================================

  int get _passwordStrength {
    final String password = _passwordController.text;

    if (password.isEmpty) {
      return 0;
    }

    int score = 0;

    if (password.length >= 8) {
      score++;
    }

    if (RegExp(r'[A-Z]').hasMatch(password)) {
      score++;
    }

    if (RegExp(r'[a-z]').hasMatch(password)) {
      score++;
    }

    if (RegExp(r'[0-9]').hasMatch(password)) {
      score++;
    }

    if (RegExp(
      r'''[!@#$%^&*(),.?":{}|<>_\-+=/\\[\];`~]''',
    ).hasMatch(password)) {
      score++;
    }

    return score;
  }

  // ============================================================
  // PASSWORD STRENGTH TEXT
  // ============================================================

  String get _passwordStrengthText {
    switch (_passwordStrength) {
      case 1:
      case 2:
        return 'Weak';

      case 3:
      case 4:
        return 'Medium';

      case 5:
        return 'Strong';

      default:
        return '';
    }
  }

  // ============================================================
  // PASSWORD STRENGTH COLOR
  // ============================================================

  Color get _passwordStrengthColor {
    switch (_passwordStrength) {
      case 1:
      case 2:
        return Colors.redAccent;

      case 3:
      case 4:
        return orange;

      case 5:
        return primaryGreen;

      default:
        return Colors.transparent;
    }
  }

  // ============================================================
  // DISPOSE
  // ============================================================

  @override
  void dispose() {
    _passwordController.removeListener(_onPasswordChanged);

    _nameController.dispose();
    _emailController.dispose();
    _mobileController.dispose();
    _passwordController.dispose();
    _confirmPasswordController.dispose();

    _nameFocusNode.dispose();
    _emailFocusNode.dispose();
    _mobileFocusNode.dispose();
    _passwordFocusNode.dispose();
    _confirmPasswordFocusNode.dispose();

    super.dispose();
  }

  // ============================================================
  // EMAIL VALIDATION
  // ============================================================

  // Same rule as the backend's EMAIL_PATTERN, so an address the app
  // accepts is never rejected by the server.
  bool _isValidEmail(String email) {
    final RegExp emailRegex = RegExp(
      r'^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$',
    );

    return emailRegex.hasMatch(email);
  }

  // Letters, spaces, dots, apostrophes and hyphens; at least 2 letters.
  bool _isValidName(String name) {
    return RegExp(r"^[A-Za-z][A-Za-z .'-]*[A-Za-z.]$").hasMatch(name) &&
        name.replaceAll(RegExp(r'[^A-Za-z]'), '').length >= 2;
  }

  // Indian mobile numbers are 10 digits and start with 6, 7, 8 or 9.
  bool _isValidMobile(String mobile) {
    return RegExp(r'^[6-9][0-9]{9}$').hasMatch(mobile);
  }

  // ============================================================
  // SIGNUP
  // ============================================================

  Future<void> _signup() async {
    // The keyboard's Done key can call this while a request is running.
    if (_isLoading) return;

    FocusScope.of(context).unfocus();

    final String name =
        _nameController.text.trim().replaceAll(RegExp(r'\s+'), ' ');
    final String email = _emailController.text.trim().toLowerCase();
    final String mobile = _mobileController.text.trim();
    final String password = _passwordController.text;

    if (name.isEmpty) {
      _showMessage('Please enter your full name.');
      _nameFocusNode.requestFocus();
      return;
    }

    if (!_isValidName(name)) {
      _showMessage('Please enter a valid name using letters only.');
      _nameFocusNode.requestFocus();
      return;
    }

    if (email.isEmpty) {
      _showMessage('Please enter your email address.');
      _emailFocusNode.requestFocus();
      return;
    }

    if (!_isValidEmail(email)) {
      _showMessage('Please enter a valid email address.');
      _emailFocusNode.requestFocus();
      return;
    }

    if (mobile.isEmpty) {
      _showMessage('Please enter your mobile number.');
      _mobileFocusNode.requestFocus();
      return;
    }

    if (!_isValidMobile(mobile)) {
      _showMessage(
        'Please enter a valid 10-digit mobile number starting with 6-9.',
      );
      _mobileFocusNode.requestFocus();
      return;
    }

    if (password.isEmpty) {
      _showMessage('Please create a password.');
      _passwordFocusNode.requestFocus();
      return;
    }

    if (password != password.trim()) {
      _showMessage('Password cannot start or end with a space.');
      _passwordFocusNode.requestFocus();
      return;
    }

    if (password.length < 8 ||
        !RegExp(r'[A-Za-z]').hasMatch(password) ||
        !RegExp(r'[0-9]').hasMatch(password)) {
      _showMessage(
        'Password must be at least 8 characters with a letter and a number.',
      );
      _passwordFocusNode.requestFocus();
      return;
    }

    if (_confirmPasswordController.text.isEmpty) {
      _showMessage('Please confirm your password.');
      _confirmPasswordFocusNode.requestFocus();
      return;
    }

    if (password != _confirmPasswordController.text) {
      _showMessage('Password and confirm password do not match.');
      _confirmPasswordFocusNode.requestFocus();
      return;
    }

    if (!_acceptedTerms) {
      _showMessage('Please accept the Terms & Conditions to continue.');
      return;
    }

    setState(() {
      _isLoading = true;
    });

    try {
      // First save the customer in the Spring Boot database.
      await AuthApiService.registerCustomer(
        name: name,
        email: email,
        phone: mobile,
        password: password,
      );

      final SharedPreferences prefs =
      await SharedPreferences.getInstance();

      await prefs.setString('sangam_signup_name', name);
      await prefs.setString('sangam_signup_email', email);
      await prefs.setString('sangam_signup_mobile', mobile);
      // The password is checked by the backend at login; never keep it
      // on the phone. Also clear one saved by older versions of the app.
      await prefs.remove('sangam_signup_password');
      await prefs.setBool('sangam_account_created', true);
      await prefs.setString('sangam_customer_mobile', mobile);
      await prefs.setBool('sangam_profile_completed', false);
      await prefs.setBool('sangam_is_logged_in', true);

      // Save customer details used by the profile and customer screens.
      await prefs.setString('sangam_customer_name', name);
      await prefs.setString('sangam_customer_email', email);

      if (!mounted) return;

      setState(() {
        _isLoading = false;
      });

      _showMessage('Account created successfully!', success: true);

      await Future<void>.delayed(const Duration(milliseconds: 500));
      if (!mounted) return;

      // Preserve the existing Register -> Home navigation.
      Navigator.of(context).pushAndRemoveUntil(
        MaterialPageRoute<void>(
          builder: (_) => const HomeScreen(),
        ),
            (route) => false,
      );
    } catch (e) {
      if (!mounted) return;

      setState(() {
        _isLoading = false;
      });

      _showMessage(e.toString().replaceFirst('Exception: ', ''));
    }
  }

  // ============================================================
  // SNACKBAR
  // ============================================================

  void _showMessage(
      String message, {
        bool success = false,
      }) {
    if (!mounted) {
      return;
    }

    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(
        SnackBar(
          content: Row(
            children: [
              Icon(
                success
                    ? Icons.check_circle_rounded
                    : Icons.info_outline_rounded,
                color: Colors.white,
              ),
              const SizedBox(width: 10),
              Expanded(
                child: Text(
                  message,
                  style: const TextStyle(
                    color: Colors.white,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
            ],
          ),
          backgroundColor:
          success ? primaryGreen : darkGreen,
          behavior: SnackBarBehavior.floating,
          margin: const EdgeInsets.all(20),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
          ),
        ),
      );
  }

  // ============================================================
  // BUILD
  // ============================================================

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: cream,
      body: SafeArea(
        child: LayoutBuilder(
          builder: (
              BuildContext context,
              BoxConstraints constraints,
              ) {
            final bool isDesktop =
                constraints.maxWidth >= 900;

            if (isDesktop) {
              return _buildDesktopLayout();
            }

            return _buildMobileLayout();
          },
        ),
      ),
    );
  }


  // ============================================================
  // REGISTRATION BACKGROUND + RESPONSIVE LAYOUT (UI ONLY)
  // ============================================================

  Widget _buildDairyScenery({required Widget child}) {
    return Stack(
      fit: StackFit.expand,
      children: [
        Positioned.fill(
          child: Image.asset(
            'assets/images/sangam_farm.png',
            fit: BoxFit.cover,
            alignment: Alignment.center,
            errorBuilder: (context, error, stackTrace) => const DecoratedBox(
              decoration: BoxDecoration(
                gradient: LinearGradient(
                  begin: Alignment.topCenter,
                  end: Alignment.bottomCenter,
                  colors: [
                    Color(0xFFB8E2FF),
                    Color(0xFFEAF6FF),
                    Color(0xFF9BCF83),
                  ],
                ),
              ),
            ),
          ),
        ),
        Positioned.fill(
          child: ColoredBox(
            color: Color(0x26051D3D),
          ),
        ),
        child,
      ],
    );
  }

  // Same centered-card layout style as the Sangam Dairy Login screen.
  // Only presentation is changed; all signup handlers remain untouched.
  Widget _buildDesktopLayout() {
    return _buildDairyScenery(
      child: Center(
        child: SingleChildScrollView(
          padding: const EdgeInsets.symmetric(horizontal: 20, vertical: 18),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 470),
            child: Container(
              padding: const EdgeInsets.fromLTRB(30, 22, 30, 22),
              decoration: BoxDecoration(
                color: const Color(0xFFFFFEFC),
                borderRadius: BorderRadius.circular(26),
                border: Border.all(
                  color: const Color(0xFFE5EDF8),
                  width: 1,
                ),
                boxShadow: [
                  BoxShadow(
                    color: const Color(0xFF102C50).withValues(alpha: 0.20),
                    blurRadius: 34,
                    offset: const Offset(0, 16),
                  ),
                ],
              ),
              child: _buildDesktopContent(),
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildDesktopContent() {
    return Column(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Center(child: _buildLogo(size: 62)),
        const SizedBox(height: 9),
        const Text(
          'Create Your Account',
          textAlign: TextAlign.center,
          style: TextStyle(
            color: Color(0xFF123B82),
            fontSize: 25,
            fontWeight: FontWeight.w900,
            letterSpacing: -0.4,
          ),
        ),
        const SizedBox(height: 5),
        const Text(
          'Join Sangam Dairy for fresh & pure dairy products',
          textAlign: TextAlign.center,
          style: TextStyle(
            color: Color(0xFF68778D),
            fontSize: 12,
            height: 1.35,
          ),
        ),
        const SizedBox(height: 18),
        _buildNameField(),
        const SizedBox(height: 10),
        _buildEmailField(),
        const SizedBox(height: 10),
        _buildMobileField(),
        const SizedBox(height: 10),
        _buildPasswordField(),
        const SizedBox(height: 10),
        _buildConfirmPasswordField(),
        const SizedBox(height: 7),
        _buildPasswordStrength(),
        const SizedBox(height: 9),
        _buildTerms(),
        const SizedBox(height: 13),
        _buildSignupButton(),
        const SizedBox(height: 12),
        _buildBackToLogin(),
      ],
    );
  }

  Widget _buildMobileLayout() {
    return _buildDairyScenery(
      child: Center(
        child: SingleChildScrollView(
          padding: const EdgeInsets.fromLTRB(16, 18, 16, 22),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 470),
            child: Container(
              padding: const EdgeInsets.fromLTRB(22, 22, 22, 22),
              decoration: BoxDecoration(
                color: const Color(0xFFFFFEFC),
                borderRadius: BorderRadius.circular(24),
                border: Border.all(color: const Color(0xFFE5EDF8)),
                boxShadow: [
                  BoxShadow(
                    color: const Color(0xFF102C50).withValues(alpha: 0.18),
                    blurRadius: 26,
                    offset: const Offset(0, 12),
                  ),
                ],
              ),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Center(child: _buildLogo(size: 62)),
                  const SizedBox(height: 10),
                  const Text(
                    'Create Your Account',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: Color(0xFF123B82),
                      fontSize: 23,
                      fontWeight: FontWeight.w900,
                    ),
                  ),
                  const SizedBox(height: 5),
                  const Text(
                    'Join Sangam Dairy for fresh & pure dairy products',
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      color: Color(0xFF68778D),
                      fontSize: 12,
                    ),
                  ),
                  const SizedBox(height: 17),
                  _buildNameField(),
                  const SizedBox(height: 10),
                  _buildEmailField(),
                  const SizedBox(height: 10),
                  _buildMobileField(),
                  const SizedBox(height: 10),
                  _buildPasswordField(),
                  const SizedBox(height: 10),
                  _buildConfirmPasswordField(),
                  const SizedBox(height: 7),
                  _buildPasswordStrength(),
                  const SizedBox(height: 9),
                  _buildTerms(),
                  const SizedBox(height: 13),
                  _buildSignupButton(),
                  const SizedBox(height: 12),
                  _buildBackToLogin(),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }

  // ============================================================
  // LOGO
  // ============================================================

  Widget _buildLogo({required double size}) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          width: size,
          height: size,
          padding: const EdgeInsets.all(5),
          decoration: BoxDecoration(
            color: primaryGreen,
            borderRadius: BorderRadius.circular(18),
            boxShadow: [
              BoxShadow(
                color: Colors.black.withValues(alpha: 0.10),
                blurRadius: 14,
                offset: const Offset(0, 7),
              ),
            ],
          ),
          child: ClipRRect(
            borderRadius: BorderRadius.circular(13),
            child: Image.asset(
              sangamLogo,
              fit: BoxFit.contain,
              errorBuilder: (context, error, stackTrace) => const Icon(
                Icons.water_drop_rounded,
                color: Colors.white,
                size: 34,
              ),
            ),
          ),
        ),
        const SizedBox(width: 14),
        Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          mainAxisSize: MainAxisSize.min,
          children: const [
            Text(
              'SANGAM',
              style: TextStyle(
                color: Color(0xFF173B68),
                fontSize: 23,
                letterSpacing: 1.3,
                fontWeight: FontWeight.w900,
              ),
            ),
            Text(
              'DAIRY',
              style: TextStyle(
                color: Color(0xFF0875D1),
                fontSize: 10,
                letterSpacing: 3.2,
                fontWeight: FontWeight.w800,
              ),
            ),
            SizedBox(height: 3),
            Text(
              'FARM FRESH. PURE ALWAYS.',
              style: TextStyle(
                color: Color(0xFF0875D1),
                fontSize: 7,
                letterSpacing: 0.4,
                fontWeight: FontWeight.w800,
              ),
            ),
          ],
        ),
      ],
    );
  }

  // ============================================================
  // NAME FIELD
  // ============================================================

  Widget _buildNameField() {
    return _buildTextField(
      controller: _nameController,
      focusNode: _nameFocusNode,
      label: 'Full name',
      hint: 'Enter your full name',
      icon: Icons.person_outline_rounded,
      keyboardType: TextInputType.name,
      textInputAction: TextInputAction.next,
      textCapitalization: TextCapitalization.words,
      autofillHints: const [AutofillHints.name],
      maxLength: 50,
      onSubmitted: (_) {
        _emailFocusNode.requestFocus();
      },
    );
  }

  // ============================================================
  // EMAIL FIELD
  // ============================================================

  Widget _buildEmailField() {
    return _buildTextField(
      controller: _emailController,
      focusNode: _emailFocusNode,
      label: 'Email address',
      hint: 'Enter your email address',
      icon: Icons.mail_outline_rounded,
      keyboardType: TextInputType.emailAddress,
      textInputAction: TextInputAction.next,
      autofillHints: const [AutofillHints.email],
      inputFormatters: [FilteringTextInputFormatter.deny(RegExp(r'\s'))],
      onSubmitted: (_) {
        _mobileFocusNode.requestFocus();
      },
    );
  }

  // ============================================================
  // MOBILE FIELD
  // ============================================================

  Widget _buildMobileField() {
    return _buildTextField(
      controller: _mobileController,
      focusNode: _mobileFocusNode,
      label: 'Mobile number',
      hint: '10-digit mobile number',
      icon: Icons.phone_outlined,
      keyboardType: TextInputType.number,
      textInputAction: TextInputAction.next,
      autofillHints: const [AutofillHints.telephoneNumberNational],
      inputFormatters: [FilteringTextInputFormatter.digitsOnly],
      maxLength: 10,
      onSubmitted: (_) {
        _passwordFocusNode.requestFocus();
      },
    );
  }

  // ============================================================
  // PASSWORD FIELD
  // ============================================================

  Widget _buildPasswordField() {
    final bool hasPassword =
        _passwordController.text.isNotEmpty;

    return _buildTextField(
      controller: _passwordController,
      focusNode: _passwordFocusNode,
      label: 'Password',
      hint: 'Create a password (min 8)',
      autofillHints: const [AutofillHints.newPassword],
      icon: Icons.lock_outline_rounded,
      obscureText: _obscurePassword,
      keyboardType: TextInputType.visiblePassword,
      textInputAction: TextInputAction.next,
      onSubmitted: (_) {
        _confirmPasswordFocusNode.requestFocus();
      },
      focused: hasPassword,
      suffixIcon: IconButton(
        tooltip: _obscurePassword
            ? 'Show password'
            : 'Hide password',
        onPressed: () {
          setState(() {
            _obscurePassword =
            !_obscurePassword;
          });
        },
        icon: Icon(
          _obscurePassword
              ? Icons.visibility_outlined
              : Icons.visibility_off_outlined,
          color: Colors.grey.shade500,
          size: 23,
        ),
      ),
    );
  }

  // ============================================================
  // CONFIRM PASSWORD FIELD
  // ============================================================

  Widget _buildConfirmPasswordField() {
    return _buildTextField(
      controller: _confirmPasswordController,
      focusNode: _confirmPasswordFocusNode,
      label: 'Confirm password',
      hint: 'Re-enter your password',
      icon: Icons.lock_outline_rounded,
      obscureText: _obscureConfirmPassword,
      keyboardType: TextInputType.visiblePassword,
      textInputAction: TextInputAction.done,
      suffixIcon: IconButton(
        tooltip: _obscureConfirmPassword
            ? 'Show confirm password'
            : 'Hide confirm password',
        onPressed: () {
          setState(() {
            _obscureConfirmPassword =
            !_obscureConfirmPassword;
          });
        },
        icon: Icon(
          _obscureConfirmPassword
              ? Icons.visibility_outlined
              : Icons.visibility_off_outlined,
          color: Colors.grey.shade500,
          size: 23,
        ),
      ),
      onSubmitted: (_) {
        _signup();
      },
    );
  }

  // ============================================================
  // COMMON TEXT FIELD
  // ============================================================

  Widget _buildTextField({
    required TextEditingController controller,
    required FocusNode focusNode,
    required String label,
    required String hint,
    required IconData icon,
    TextInputType? keyboardType,
    TextInputAction? textInputAction,
    bool obscureText = false,
    Widget? suffixIcon,
    String? prefixText,
    int? maxLength,
    bool focused = false,
    void Function(String)? onSubmitted,
    TextCapitalization textCapitalization = TextCapitalization.none,
    List<TextInputFormatter>? inputFormatters,
    Iterable<String>? autofillHints,
  }) {
    return SizedBox(
      height: 52,
      child: TextField(
        controller: controller,
        focusNode: focusNode,
        obscureText: obscureText,
        keyboardType: keyboardType,
        textInputAction: textInputAction,
        textCapitalization: textCapitalization,
        inputFormatters: inputFormatters,
        autofillHints: autofillHints,
        autocorrect: !obscureText,
        enableSuggestions: !obscureText,
        maxLength: maxLength,
        onSubmitted: onSubmitted,
        style: const TextStyle(
          color: Color(0xFF26364D),
          fontSize: 13.5,
          fontWeight: FontWeight.w600,
        ),
        decoration: InputDecoration(
          hintText: hint,
          hintStyle: const TextStyle(
            color: Color(0xFF98A3B3),
            fontSize: 13,
            fontWeight: FontWeight.w500,
          ),
          counterText: '',
          filled: true,
          fillColor: const Color(0xFFFFFFFF),
          prefixIcon: Icon(
            icon,
            color: const Color(0xFF0874D1),
            size: 18,
          ),
          prefixIconConstraints: const BoxConstraints(
            minWidth: 38,
            minHeight: 40,
          ),
          prefixText: prefixText == null ? null : '$prefixText ',
          prefixStyle: const TextStyle(
            color: Color(0xFF26364D),
            fontWeight: FontWeight.w700,
            fontSize: 13,
          ),
          suffixIcon: suffixIcon,
          contentPadding: const EdgeInsets.symmetric(
            horizontal: 14,
            vertical: 14,
          ),
          border: OutlineInputBorder(
            borderRadius: BorderRadius.circular(15),
            borderSide: const BorderSide(
              color: Color(0xFFD8E3F1),
              width: 1.1,
            ),
          ),
          enabledBorder: OutlineInputBorder(
            borderRadius: BorderRadius.circular(15),
            borderSide: const BorderSide(
              color: Color(0xFFD8E3F1),
              width: 1.1,
            ),
          ),
          focusedBorder: OutlineInputBorder(
            borderRadius: BorderRadius.circular(15),
            borderSide: const BorderSide(
              color: Color(0xFF0874D1),
              width: 1.6,
            ),
          ),
        ),
      ),
    );
  }

  // ============================================================
  // PASSWORD STRENGTH
  // ============================================================

  Widget _buildPasswordStrength() {
    final int strength = _passwordStrength;

    if (strength == 0) {
      return const SizedBox.shrink();
    }

    return Row(
      crossAxisAlignment:
      CrossAxisAlignment.center,
      children: [
        Expanded(
          child: Row(
            children: List.generate(
              5,
                  (int index) {
                final bool filled =
                    index < strength;

                return Expanded(
                  child: Container(
                    height: 6,
                    margin: EdgeInsets.only(
                      right:
                      index == 4 ? 0 : 5,
                    ),
                    decoration:
                    BoxDecoration(
                      color: filled
                          ? _passwordStrengthColor
                          : const Color(
                        0xFFE1E5E2,
                      ),
                      borderRadius:
                      BorderRadius.circular(
                        10,
                      ),
                    ),
                  ),
                );
              },
            ),
          ),
        ),

        const SizedBox(width: 14),

        AnimatedContainer(
          duration:
          const Duration(milliseconds: 180),
          padding:
          const EdgeInsets.symmetric(
            horizontal: 14,
            vertical: 7,
          ),
          decoration: BoxDecoration(
            color: _passwordStrengthColor
                .withValues(alpha: 0.10),
            borderRadius:
            BorderRadius.circular(20),
          ),
          child: Text(
            _passwordStrengthText,
            style: TextStyle(
              color: _passwordStrengthColor,
              fontSize: 12,
              fontWeight: FontWeight.w900,
            ),
          ),
        ),
      ],
    );
  }

  // ============================================================
  // TERMS
  // ============================================================

  Widget _buildTerms() {
    return Row(
      crossAxisAlignment:
      CrossAxisAlignment.start,
      children: [
        SizedBox(
          width: 24,
          height: 24,
          child: Checkbox(
            value: _acceptedTerms,
            activeColor: const Color(0xFF0866D5),
            checkColor: Colors.white,
            shape: RoundedRectangleBorder(
              borderRadius:
              BorderRadius.circular(5),
            ),
            onChanged: (bool? value) {
              setState(() {
                _acceptedTerms =
                    value ?? false;
              });
            },
          ),
        ),

        const SizedBox(width: 8),

        Expanded(
          child: Wrap(
            children: [
              const Text(
                'By continuing, you agree to our ',
                style: TextStyle(
                  color: Colors.black45,
                  fontSize: 12,
                  height: 1.5,
                ),
              ),

              GestureDetector(
                onTap: _showTerms,
                child: const Text(
                  'Terms & Conditions',
                  style: TextStyle(
                    color: primaryGreen,
                    fontSize: 12,
                    fontWeight:
                    FontWeight.w800,
                    height: 1.5,
                  ),
                ),
              ),

              const Text(
                ' and ',
                style: TextStyle(
                  color: Colors.black45,
                  fontSize: 12,
                  height: 1.5,
                ),
              ),

              GestureDetector(
                onTap: _showPrivacy,
                child: const Text(
                  'Privacy Policy',
                  style: TextStyle(
                    color: primaryGreen,
                    fontSize: 12,
                    fontWeight:
                    FontWeight.w800,
                    height: 1.5,
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }

  // ============================================================
  // SIGNUP BUTTON
  // ============================================================

  Widget _buildSignupButton() {
    return SizedBox(
      width: double.infinity,
      height: 58,
      child: ElevatedButton(
        onPressed: _isLoading ? null : _signup,
        style: ElevatedButton.styleFrom(
          backgroundColor: const Color(0xFF0866D5),
          disabledBackgroundColor: const Color(0xFF86B8F0),
          foregroundColor: Colors.white,
          elevation: 2,
          shadowColor: const Color(0xFF0866D5).withValues(alpha: 0.25),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(30),
          ),
        ),
        child: _isLoading
            ? const SizedBox(
          width: 23,
          height: 23,
          child: CircularProgressIndicator(strokeWidth: 2.5, color: Colors.white),
        )
            : const Text(
          'Register',
          style: TextStyle(fontSize: 17, fontWeight: FontWeight.w900),
        ),
      ),
    );
  }

  // ============================================================
  // BACK TO LOGIN
  // ============================================================

  Widget _buildBackToLogin() {
    return Center(
      child: Wrap(
        alignment: WrapAlignment.center,
        children: [
          const Text(
            'Already have an account? ',
            style: TextStyle(
              color: textGrey,
              fontSize: 13,
            ),
          ),

          GestureDetector(
            onTap: () {
              Navigator.of(context).pop();
            },
            child: const Text(
              'Login',
              style: TextStyle(
                color: primaryGreen,
                fontSize: 13,
                fontWeight: FontWeight.w900,
              ),
            ),
          ),
        ],
      ),
    );
  }

  // ============================================================
  // TRUST ROW
  // ============================================================

  Widget _buildTrustRow() {
    return Container(
      width: double.infinity,
      padding:
      const EdgeInsets.symmetric(
        horizontal: 18,
        vertical: 16,
      ),
      decoration: BoxDecoration(
        color: lightGreen,
        borderRadius:
        BorderRadius.circular(18),
        border: Border.all(
          color: const Color(0xFFD6E8DC),
        ),
      ),
      child: Wrap(
        alignment:
        WrapAlignment.spaceEvenly,
        runSpacing: 14,
        children: const [
          _TrustItem(
            icon: Icons.verified_user_outlined,
            title: 'Trusted',
            subtitle: 'Quality products',
          ),
          _TrustItem(
            icon: Icons.local_shipping_outlined,
            title: 'Fresh Delivery',
            subtitle: 'At your doorstep',
          ),
          _TrustItem(
            icon: Icons.lock_outline_rounded,
            title: 'Secure',
            subtitle: 'Your data stays private',
          ),
        ],
      ),
    );
  }

  // ============================================================
  // TERMS DIALOG
  // ============================================================

  void _showTerms() {
    showDialog<void>(
      context: context,
      builder: (BuildContext dialogContext) {
        return AlertDialog(
          shape: RoundedRectangleBorder(
            borderRadius:
            BorderRadius.circular(22),
          ),
          title: const Text(
            'Terms & Conditions',
            style: TextStyle(
              color: darkGreen,
              fontWeight: FontWeight.w900,
            ),
          ),
          content:
          const SingleChildScrollView(
            child: Text(
              'By creating an account with Sangam Dairy, '
                  'you agree to provide accurate account information '
                  'and use the application responsibly.\n\n'
                  'Product availability, prices and delivery times '
                  'may change from time to time.\n\n'
                  'Please review your information before placing orders.',
              style: TextStyle(
                color: Colors.black87,
                height: 1.6,
              ),
            ),
          ),
          actions: [
            TextButton(
              onPressed: () {
                Navigator.of(dialogContext).pop();
              },
              child: const Text(
                'Close',
                style: TextStyle(
                  color: primaryGreen,
                  fontWeight:
                  FontWeight.w800,
                ),
              ),
            ),
          ],
        );
      },
    );
  }

  // ============================================================
  // PRIVACY DIALOG
  // ============================================================

  void _showPrivacy() {
    showDialog<void>(
      context: context,
      builder: (BuildContext dialogContext) {
        return AlertDialog(
          shape: RoundedRectangleBorder(
            borderRadius:
            BorderRadius.circular(22),
          ),
          title: const Text(
            'Privacy Policy',
            style: TextStyle(
              color: darkGreen,
              fontWeight: FontWeight.w900,
            ),
          ),
          content:
          const SingleChildScrollView(
            child: Text(
              'Sangam Dairy respects your privacy. '
                  'The information provided during account creation '
                  'is used for authentication, shopping and delivery services.\n\n'
                  'Your password is not displayed to other users.',
              style: TextStyle(
                color: Colors.black87,
                height: 1.6,
              ),
            ),
          ),
          actions: [
            TextButton(
              onPressed: () {
                Navigator.of(dialogContext).pop();
              },
              child: const Text(
                'Close',
                style: TextStyle(
                  color: primaryGreen,
                  fontWeight:
                  FontWeight.w800,
                ),
              ),
            ),
          ],
        );
      },
    );
  }
}

// ================================================================
// FARM PANEL FEATURE (UI ONLY)
// ================================================================

class _FarmFeature extends StatelessWidget {
  final IconData icon;
  final String title;

  const _FarmFeature({required this.icon, required this.title});

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
      decoration: BoxDecoration(
        color: Colors.white.withValues(alpha: 0.18),
        borderRadius: BorderRadius.circular(14),
        border: Border.all(color: Colors.white.withValues(alpha: 0.28)),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icon, color: Colors.white, size: 19),
          const SizedBox(width: 7),
          Text(
            title,
            style: const TextStyle(
              color: Colors.white,
              fontSize: 11,
              fontWeight: FontWeight.w800,
            ),
          ),
        ],
      ),
    );
  }
}

// ================================================================
// TRUST ITEM
// ================================================================

class _TrustItem extends StatelessWidget {
  final IconData icon;

  final String title;

  final String subtitle;

  const _TrustItem({
    required this.icon,
    required this.title,
    required this.subtitle,
  });

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 145,
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(
            width: 38,
            height: 38,
            decoration: BoxDecoration(
              color: Colors.white,
              shape: BoxShape.circle,
              border: Border.all(
                color: const Color(
                  0xFFD5E7DB,
                ),
              ),
            ),
            child: Icon(
              icon,
              color: primaryGreen,
              size: 19,
            ),
          ),

          const SizedBox(width: 8),

          Expanded(
            child: Column(
              crossAxisAlignment:
              CrossAxisAlignment.start,
              children: [
                Text(
                  title,
                  style: const TextStyle(
                    color: darkGreen,
                    fontSize: 11.5,
                    fontWeight:
                    FontWeight.w900,
                  ),
                ),

                const SizedBox(height: 2),

                Text(
                  subtitle,
                  style: const TextStyle(
                    color: textGrey,
                    fontSize: 9.5,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}