
import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'otp_screen.dart';
import '../../services/auth_api_service.dart';
import 'signup_screen.dart';
import '../home/home_screen.dart';
import 'package:google_sign_in/google_sign_in.dart';
import 'google_web_button_stub.dart'
    if (dart.library.js_interop) 'google_web_button_web.dart';

class LoginScreen extends StatefulWidget {
  const LoginScreen({super.key});

  @override
  State<LoginScreen> createState() => _LoginScreenState();
}

class _LoginScreenState extends State<LoginScreen> {
  // ============================================================
  // COLORS
  // ============================================================

  static const Color primaryGreen = Color(0xFF0875D1);
  static const Color darkGreen = Color(0xFF173B68);
  static const Color cream = Color(0xFFFFFFFF);
  static const Color orange = Color(0xFFFFB52E);

  // ============================================================
  // CONTROLLERS
  // ============================================================

  final TextEditingController _emailController =
  TextEditingController();

  final TextEditingController _passwordController =
  TextEditingController();

  final TextEditingController _mobileController =
  TextEditingController();

  final FocusNode _emailFocusNode = FocusNode();

  final FocusNode _passwordFocusNode = FocusNode();

  final FocusNode _mobileFocusNode = FocusNode();

  // ============================================================
  // STATE
  // ============================================================

  int _loginMode = 0; // 0 = Email & Password, 1 = Mobile & OTP

  bool _obscurePassword = true;

  bool _isLoading = false;

  bool _isGoogleLoading = false;

  bool _isAppleLoading = false;

  // Apple sign-in is only offered on Apple devices.
  bool get _showAppleLogin =>
      !kIsWeb &&
      (defaultTargetPlatform == TargetPlatform.iOS ||
          defaultTargetPlatform == TargetPlatform.macOS);

  // ============================================================
  // DISPOSE
  // ============================================================
  StreamSubscription<GoogleSignInAuthenticationEvent>? _googleAuthSubscription;

  @override
  void initState() {
    super.initState();

    _googleAuthSubscription =
        GoogleSignIn.instance.authenticationEvents.listen(
              (event) {
            if (event is GoogleSignInAuthenticationEventSignIn) {
              _handleGoogleSignIn(event.user);
            }
          },
          onError: (Object error) {
            if (!mounted) return;
            setState(() => _isGoogleLoading = false);
            _showGoogleError(error);
          },
        );
  }

  @override
  void dispose() {
    _googleAuthSubscription?.cancel();
    _emailController.dispose();
    _passwordController.dispose();
    _mobileController.dispose();
    _emailFocusNode.dispose();
    _passwordFocusNode.dispose();
    _mobileFocusNode.dispose();
    super.dispose();
  }

  // ============================================================
  // LOGIN (EMAIL & OTP)
  // ============================================================

  Future<void> _login() async {
    if (_isLoading) return;
    FocusScope.of(context).unfocus();
    final String email = _emailController.text.trim().toLowerCase();
    if (email.isEmpty) { _showMessage('Please enter your email address.'); _emailFocusNode.requestFocus(); return; }
    if (!_isValidEmail(email)) { _showMessage('Please enter a valid email address.'); _emailFocusNode.requestFocus(); return; }

    setState(() => _isLoading = true);
    try {
      await AuthApiService.requestEmailOtp(email);
      if (!mounted) return;
      setState(() => _isLoading = false);
      Navigator.of(context).push(MaterialPageRoute<void>(builder: (_) => OtpScreen(email: email)));
    } catch (error) {
      if (!mounted) return;
      setState(() => _isLoading = false);
      final message = error.toString().replaceFirst('Exception: ', '');
      // A code was sent less than 60 seconds ago (e.g. the user went back
      // from the OTP screen): reopen the OTP screen instead of blocking.
      if (message.contains('Please wait')) {
        _showMessage('A code was already sent. Please check your email.');
        Navigator.of(context).push(
          MaterialPageRoute<void>(builder: (_) => OtpScreen(email: email)),
        );
        return;
      }
      _showMessage(message);
    }
  }

  // ============================================================
  // LOGIN WITH MOBILE & PASSWORD (STRICT VALIDATION)
  // ============================================================

  Future<void> _loginWithMobilePassword() async {
    FocusScope.of(context).unfocus();
    final String mobile = _mobileController.text.trim();
    final String password = _passwordController.text;

    if (mobile.isEmpty) {
      _showMessage('Please enter your mobile number.');
      _mobileFocusNode.requestFocus();
      return;
    }
    if (!RegExp(r'^[0-9]{10}$').hasMatch(mobile)) {
      _showMessage('Please enter a valid 10-digit mobile number.');
      _mobileFocusNode.requestFocus();
      return;
    }
    if (password.isEmpty) {
      _showMessage('Please enter your password.');
      _passwordFocusNode.requestFocus();
      return;
    }

    setState(() => _isLoading = true);
    try {
      // The backend checks the password, so login works on any device,
      // not only the one the account was created on.
      final response = await AuthApiService.loginWithPassword(
        phone: mobile,
        password: password,
      );

      final SharedPreferences prefs = await SharedPreferences.getInstance();
      // Older app versions kept the password on the phone; remove it.
      await prefs.remove('sangam_signup_password');
      await prefs.setBool('sangam_is_logged_in', true);
      await prefs.setString(
        'sangam_customer_mobile',
        response['phone']?.toString() ?? mobile,
      );

      final name = (response['name']?.toString() ?? '').trim();
      if (name.isNotEmpty) {
        await prefs.setString('sangam_customer_name', name);
      }

      if (!mounted) return;
      setState(() => _isLoading = false);
      Navigator.of(context).pushAndRemoveUntil(
        MaterialPageRoute<void>(builder: (_) => const HomeScreen()),
            (route) => false,
      );
    } catch (error) {
      if (!mounted) return;
      setState(() => _isLoading = false);
      _showMessage(error.toString().replaceFirst('Exception: ', ''));
    }
  }

  // ============================================================
  // EMAIL VALIDATION
  // ============================================================

  bool _isValidEmail(String email) {
    final RegExp emailRegex = RegExp(
      r'^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$',
    );

    return emailRegex.hasMatch(email);
  }

  // ============================================================
  // FORGOT PASSWORD
  // ============================================================

  Future<void> _forgotPassword() async {
    FocusScope.of(context).unfocus();

    final String email =
    _emailController.text.trim();

    if (email.isEmpty) {
      _showMessage(
        'Enter your email address first.',
      );

      _emailFocusNode.requestFocus();

      return;
    }

    if (!_isValidEmail(email)) {
      _showMessage(
        'Please enter a valid email address.',
      );

      _emailFocusNode.requestFocus();

      return;
    }

    showDialog<void>(
      context: context,
      builder: (dialogContext) {
        return AlertDialog(
          backgroundColor: cream,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(22),
          ),
          title: const Row(
            children: [
              Icon(
                Icons.lock_reset_rounded,
                color: primaryGreen,
                size: 26,
              ),
              SizedBox(width: 10),
              Text(
                'Forgot Password',
                style: TextStyle(
                  color: darkGreen,
                  fontWeight: FontWeight.w900,
                ),
              ),
            ],
          ),
          content: const Text(
            'Password reset is currently available in local '
                'demo mode. Email/SMTP service can be connected '
                'later when the backend is added.',
            style: TextStyle(
              color: Colors.black54,
              height: 1.5,
            ),
          ),
          actions: [
            TextButton(
              onPressed: () {
                Navigator.pop(dialogContext);
              },
              child: const Text(
                'OK',
                style: TextStyle(
                  color: primaryGreen,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
          ],
        );
      },
    );
  }

  Future<String?> _askForPhoneNumber() async {
    final controller = TextEditingController();
    final formKey = GlobalKey<FormState>();

    final result = await showDialog<String>(
      context: context,
      barrierDismissible: false,
      builder: (dialogContext) {
        return AlertDialog(
          title: const Text('Mobile number required'),
          content: Form(
            key: formKey,
            child: TextFormField(
              controller: controller,
              keyboardType: TextInputType.phone,
              maxLength: 10,
              decoration: const InputDecoration(
                labelText: '10-digit mobile number',
                prefixText: '+91 ',
                counterText: '',
              ),
              validator: (value) {
                if (value == null ||
                    !RegExp(r'^[0-9]{10}$').hasMatch(value.trim())) {
                  return 'Enter a valid 10-digit mobile number';
                }
                return null;
              },
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialogContext),
              child: const Text('Cancel'),
            ),
            ElevatedButton(
              onPressed: () {
                if (formKey.currentState!.validate()) {
                  Navigator.pop(dialogContext, controller.text.trim());
                }
              },
              child: const Text('Continue'),
            ),
          ],
        );
      },
    );

    controller.dispose();
    return result;
  }

  Future<void> _handleGoogleSignIn(GoogleSignInAccount user) async {
    if (_isLoading) {
      if (mounted) setState(() => _isGoogleLoading = false);
      return;
    }

    try {
      final String? idToken = user.authentication.idToken;

      if (idToken == null || idToken.isEmpty) {
        throw Exception(
          'Google ID token not received. Check your Web Client ID configuration.',
        );
      }

      var response = await AuthApiService.googleLogin(idToken: idToken);

      if (!mounted) return;

      if (response['needsPhone'] == true) {
        final phone = await _askForPhoneNumber();
        if (phone == null) {
          _showMessage('Mobile number is required to create your account.');
          return;
        }

        response = await AuthApiService.googleLogin(
          idToken: idToken,
          phone: phone,
        );
      }

      if (response['success'] != true) {
        throw Exception(
          response['message']?.toString() ?? 'Google login failed.',
        );
      }

      final prefs = await SharedPreferences.getInstance();
      await prefs.setBool('sangam_is_logged_in', true);

      final phone = response['phone']?.toString();
      if (phone != null && phone.isNotEmpty) {
        await prefs.setString('sangam_customer_mobile', phone);
      }

      // Profile, orders and checkout read the customer's name and email
      // from here, so keep them in step with the Google account.
      final name = (response['name']?.toString() ?? '').trim();
      final email = (response['email']?.toString() ?? user.email).trim();
      if (name.isNotEmpty) {
        await prefs.setString('sangam_customer_name', name);
      } else if ((user.displayName ?? '').isNotEmpty) {
        await prefs.setString('sangam_customer_name', user.displayName!);
      }
      if (email.isNotEmpty) {
        await prefs.setString('sangam_customer_email', email);
      }

      if (!mounted) return;

      Navigator.of(context).pushAndRemoveUntil(
        MaterialPageRoute<void>(
          builder: (_) => const HomeScreen(),
        ),
            (route) => false,
      );
    } catch (error) {
      if (!mounted) return;
      _showMessage(error.toString().replaceFirst('Exception: ', ''));
    } finally {
      if (mounted) {
        setState(() => _isGoogleLoading = false);
      }
    }
  }

  // ============================================================
  // GOOGLE LOGIN
  // ============================================================

  Future<void> _googleLogin() async {
    if (_isLoading || _isGoogleLoading || _isAppleLoading) {
      return;
    }

    if (kIsWeb) {
      // On web, Google requires its own rendered sign-in button.
      return;
    }

    if (!GoogleSignIn.instance.supportsAuthenticate()) {
      _showMessage('Google sign-in is not supported on this device.');
      return;
    }

    setState(() => _isGoogleLoading = true);

    try {
      await GoogleSignIn.instance.authenticate();
      // The authenticationEvents listener calls _handleGoogleSignIn.
    } catch (error) {
      if (!mounted) return;
      setState(() => _isGoogleLoading = false);
      _showGoogleError(error);
    }
  }

  // Turns Google sign-in errors into a short message. Closing the
  // account picker is not an error, so nothing is shown for it.
  void _showGoogleError(Object error) {
    debugPrint('Google sign-in error: $error');
    if (error is GoogleSignInException) {
      // Android reports a missing/mismatched OAuth client (package name or
      // SHA-1 not registered in Google Cloud) as "canceled" with
      // "[16] Account reauth failed", so it must not be silently ignored.
      if ((error.description ?? '').contains('reauth failed')) {
        _showMessage(
          'Google sign-in is not set up for this app yet. '
          'Please use email or mobile login.',
        );
        return;
      }
      switch (error.code) {
        case GoogleSignInExceptionCode.canceled:
        case GoogleSignInExceptionCode.interrupted:
          return;
        case GoogleSignInExceptionCode.clientConfigurationError:
        case GoogleSignInExceptionCode.providerConfigurationError:
          _showMessage(
            'Google sign-in is not set up for this app yet. '
            'Please use email or mobile login.',
          );
          return;
        case GoogleSignInExceptionCode.uiUnavailable:
          _showMessage('Google sign-in could not open. Please try again.');
          return;
        default:
          _showMessage('Google sign-in failed. Please try again.');
          return;
      }
    }
    _showMessage(error.toString().replaceFirst('Exception: ', ''));
  }

  // ============================================================
  // APPLE LOGIN
  // ============================================================

  Future<void> _appleLogin() async {
    if (_isLoading ||
        _isGoogleLoading ||
        _isAppleLoading) {
      return;
    }

    setState(() {
      _isAppleLoading = true;
    });

    await Future<void>.delayed(
      const Duration(milliseconds: 700),
    );

    if (!mounted) return;

    setState(() {
      _isAppleLoading = false;
    });

    _showMessage(
      'Apple login will be connected later.',
    );
  }

  // ============================================================
  // MESSAGE
  // ============================================================

  void _showMessage(
      String message, {
        bool success = false,
      }) {
    if (!mounted) return;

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
  // SIGN UP
  // ============================================================

  void _openSignup() {
    Navigator.of(context).push(
      MaterialPageRoute(
        builder: (_) => const SignupScreen(),
      ),
    );
  }

  // ============================================================
  // TERMS
  // ============================================================

  void _showTerms() {
    showDialog<void>(
      context: context,
      builder: (dialogContext) {
        return AlertDialog(
          backgroundColor: cream,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(22),
          ),
          title: const Text(
            'Terms & Conditions',
            style: TextStyle(
              color: darkGreen,
              fontWeight: FontWeight.w900,
            ),
          ),
          content: const SingleChildScrollView(
            child: Text(
              'By using Sangam Dairy, you agree to use the '
                  'application responsibly and provide accurate '
                  'account information.\n\n'
                  'Product availability, prices and delivery '
                  'times may change from time to time.\n\n'
                  'Please review all information before placing '
                  'an order.',
              style: TextStyle(
                color: Colors.black87,
                height: 1.6,
              ),
            ),
          ),
          actions: [
            TextButton(
              onPressed: () {
                Navigator.pop(dialogContext);
              },
              child: const Text(
                'Close',
                style: TextStyle(
                  color: primaryGreen,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
          ],
        );
      },
    );
  }

  // ============================================================
  // PRIVACY
  // ============================================================

  void _showPrivacy() {
    showDialog<void>(
      context: context,
      builder: (dialogContext) {
        return AlertDialog(
          backgroundColor: cream,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(22),
          ),
          title: const Text(
            'Privacy Policy',
            style: TextStyle(
              color: darkGreen,
              fontWeight: FontWeight.w900,
            ),
          ),
          content: const SingleChildScrollView(
            child: Text(
              'Sangam Dairy respects your privacy.\n\n'
                  'Your information is used only for providing '
                  'the application experience.\n\n'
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
                Navigator.pop(dialogContext);
              },
              child: const Text(
                'Close',
                style: TextStyle(
                  color: primaryGreen,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
          ],
        );
      },
    );
  }

  // ============================================================
  // BUILD
  // ============================================================

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: cream,
      // The mobile layout has its own SafeArea so the farm photo can sit
      // behind the status bar instead of leaving a white strip on top.
      body: LayoutBuilder(
        builder: (context, constraints) {
          final bool isDesktop =
              constraints.maxWidth >= 900;

          if (isDesktop) {
            return SafeArea(child: _buildDesktopLayout());
          }

          return _buildMobileLayout();
        },
      ),
    );
  }

  // ============================================================
  // DESKTOP
  // ============================================================

  Widget _buildDesktopLayout() {
    final size = MediaQuery.of(context).size;
    return Stack(
      fit: StackFit.expand,
      children: [
        Image.asset(
          'assets/images/sangam_farm.png',
          fit: BoxFit.cover,
          errorBuilder: (_, __, ___) => const ColoredBox(color: Color(0xFFDCEEFF)),
        ),
        Container(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              begin: Alignment.topCenter,
              end: Alignment.bottomCenter,
              colors: [
                const Color(0xFF173B68).withValues(alpha: 0.08),
                const Color(0xFF173B68).withValues(alpha: 0.25),
              ],
            ),
          ),
        ),
        Center(
          child: ConstrainedBox(
            constraints: BoxConstraints(
              maxWidth: 410,
              maxHeight: size.height - 24,
            ),
            child: Container(
              margin: const EdgeInsets.symmetric(horizontal: 18, vertical: 12),
              clipBehavior: Clip.antiAlias,
              decoration: BoxDecoration(
                color: const Color(0xFFFFFEFC),
                borderRadius: BorderRadius.circular(24),
                border: Border.all(color: Colors.white, width: 1.5),
                boxShadow: [
                  BoxShadow(
                    color: const Color(0xFF173B68).withValues(alpha: 0.18),
                    blurRadius: 32,
                    offset: const Offset(0, 14),
                  ),
                ],
              ),
              child: _buildLoginPanel(),
            ),
          ),
        ),
      ],
    );
  }

  // ============================================================
  // BRAND PANEL
  // ============================================================

  Widget _buildBrandPanel() {
    return Stack(
      fit: StackFit.expand,
      children: [
        Image.asset(
          'assets/images/sangam_farm.png',
          fit: BoxFit.cover,
          errorBuilder: (
              BuildContext context,
              Object error,
              StackTrace? stackTrace,
              ) {
            return Container(
              color: darkGreen,
            );
          },
        ),
        Container(
          decoration: BoxDecoration(
            gradient: LinearGradient(
              begin: Alignment.topCenter,
              end: Alignment.bottomCenter,
              colors: [
                darkGreen.withValues(alpha: 0.28),
                darkGreen.withValues(alpha: 0.48),
                Colors.black.withValues(alpha: 0.88),
              ],
            ),
          ),
        ),
        Padding(
          padding: const EdgeInsets.fromLTRB(
            38,
            38,
            38,
            30,
          ),
          child: Column(
            crossAxisAlignment:
            CrossAxisAlignment.start,
            children: [
              _buildBrandLogo(
                light: true,
                size: 82,
              ),
              const Spacer(),
              const Text(
                'Pure Dairy.',
                style: TextStyle(
                  color: Colors.white,
                  fontSize: 40,
                  fontWeight: FontWeight.w900,
                  height: 1.05,
                ),
              ),
              const SizedBox(height: 4),
              const Text(
                'Every Day.',
                style: TextStyle(
                  color: orange,
                  fontSize: 40,
                  fontWeight: FontWeight.w900,
                  height: 1.05,
                ),
              ),
              const SizedBox(height: 18),
              const SizedBox(
                width: 390,
                child: Text(
                  'Fresh and trusted dairy products '
                      'delivered with care to your doorstep.',
                  style: TextStyle(
                    color: Colors.white,
                    fontSize: 16,
                    height: 1.5,
                    fontWeight: FontWeight.w500,
                  ),
                ),
              ),
              const SizedBox(height: 28),
              _buildTrustCard(),
              const SizedBox(height: 25),
              const Text(
                '© 2026 Sangam Dairy. All rights reserved.',
                style: TextStyle(
                  color: Colors.white70,
                  fontSize: 12,
                  fontWeight: FontWeight.w500,
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }

  // ============================================================
  // TRUST CARD
  // ============================================================

  Widget _buildTrustCard() {
    return Container(
      padding: const EdgeInsets.symmetric(
        horizontal: 18,
        vertical: 16,
      ),
      decoration: BoxDecoration(
        color: primaryGreen.withValues(alpha: 0.88),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(
          color: Colors.white.withValues(alpha: 0.18),
        ),
      ),
      child: const Row(
        children: [
          Expanded(
            child: _TrustItem(
              icon: Icons.eco_rounded,
              title: '100% Fresh',
              subtitle: 'Farm Fresh',
            ),
          ),
          Expanded(
            child: _TrustItem(
              icon: Icons.verified_rounded,
              title: 'Trusted',
              subtitle: 'Hygienic & Safe',
            ),
          ),
          Expanded(
            child: _TrustItem(
              icon: Icons.favorite_rounded,
              title: 'Pure & Natural',
              subtitle: 'Goodness Inside',
            ),
          ),
        ],
      ),
    );
  }

  // ============================================================
  // LOGIN MODE SELECTOR & FORM CONTENT
  // ============================================================

  Widget _buildLoginModeSelector() {
    return Container(
      padding: const EdgeInsets.all(4),
      decoration: BoxDecoration(
        color: const Color(0xFFEAF2FA),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Row(
        children: [
          Expanded(
            child: GestureDetector(
              onTap: () => setState(() => _loginMode = 0),
              child: Container(
                padding: const EdgeInsets.symmetric(vertical: 12),
                decoration: BoxDecoration(
                  color: _loginMode == 0 ? Colors.white : Colors.transparent,
                  borderRadius: BorderRadius.circular(12),
                  boxShadow: _loginMode == 0
                      ? [
                    BoxShadow(
                      color: Colors.black.withValues(alpha: 0.05),
                      blurRadius: 8,
                      offset: const Offset(0, 3),
                    ),
                  ]
                      : [],
                ),
                child: Center(
                  child: Text(
                    'Email & OTP',
                    style: TextStyle(
                      color: _loginMode == 0 ? primaryGreen : Colors.black54,
                      fontWeight: FontWeight.w800,
                      fontSize: 13.5,
                    ),
                  ),
                ),
              ),
            ),
          ),
          Expanded(
            child: GestureDetector(
              onTap: () => setState(() => _loginMode = 1),
              child: Container(
                padding: const EdgeInsets.symmetric(vertical: 12),
                decoration: BoxDecoration(
                  color: _loginMode == 1 ? Colors.white : Colors.transparent,
                  borderRadius: BorderRadius.circular(12),
                  boxShadow: _loginMode == 1
                      ? [
                    BoxShadow(
                      color: Colors.black.withValues(alpha: 0.05),
                      blurRadius: 8,
                      offset: const Offset(0, 3),
                    ),
                  ]
                      : [],
                ),
                child: Center(
                  child: Text(
                    'Mobile & Password',
                    style: TextStyle(
                      color: _loginMode == 1 ? primaryGreen : Colors.black54,
                      fontWeight: FontWeight.w800,
                      fontSize: 13.5,
                    ),
                  ),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildMobileField() {
    return TextField(
      controller: _mobileController,
      focusNode: _mobileFocusNode,
      keyboardType: TextInputType.number,
      textInputAction: TextInputAction.next,
      inputFormatters: [FilteringTextInputFormatter.digitsOnly],
      maxLength: 10,
      onSubmitted: (_) {
        _passwordFocusNode.requestFocus();
      },
      decoration: InputDecoration(
        counterText: '',
        hintText: '10-digit mobile number',
        hintStyle: const TextStyle(
          color: Colors.black26,
          fontSize: 15,
        ),
        prefixIcon: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 11),
          child: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(
                Icons.phone_android_rounded,
                color: primaryGreen,
                size: 22,
              ),
              const SizedBox(width: 8),
              const Text(
                '+91',
                style: TextStyle(
                  color: darkGreen,
                  fontWeight: FontWeight.w900,
                  fontSize: 15,
                ),
              ),
              const SizedBox(width: 8),
              Container(
                width: 1,
                height: 20,
                color: const Color(0xFFD9E5F2),
              ),
            ],
          ),
        ),
        filled: true,
        fillColor: Colors.white,
        contentPadding:
        const EdgeInsets.symmetric(
          horizontal: 18,
          vertical: 17,
        ),
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(
            color: Color(0xFFD9E5F2),
          ),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(
            color: Color(0xFFD9E5F2),
            width: 1.4,
          ),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(
            color: primaryGreen,
            width: 2,
          ),
        ),
      ),
    );
  }

  Widget _buildFormContent() {
    return Column(
      children: [
        _buildLoginModeSelector(),
        const SizedBox(height: 20),
        if (_loginMode == 0) ...[
          _buildFieldLabel('Email address'),
          const SizedBox(height: 8),
          _buildEmailField(),
          const SizedBox(height: 8),
          const Align(
            alignment: Alignment.centerLeft,
            child: Text(
              'We will send a one-time code to this email.',
              style: TextStyle(color: Color(0xFF78869A), fontSize: 12.5),
            ),
          ),
          const SizedBox(height: 20),
        ] else ...[
          _buildFieldLabel('Mobile number'),
          const SizedBox(height: 8),
          _buildMobileField(),
          const SizedBox(height: 16),
          _buildFieldLabel('Password'),
          const SizedBox(height: 8),
          _buildPasswordField(),
          const SizedBox(height: 8),
          Align(
            alignment: Alignment.centerRight,
            child: TextButton(
              onPressed: _forgotPassword,
              style: TextButton.styleFrom(
                padding: EdgeInsets.zero,
                minimumSize: const Size(50, 30),
                tapTargetSize: MaterialTapTargetSize.shrinkWrap,
              ),
              child: const Text(
                'Forgot Password?',
                style: TextStyle(
                  color: primaryGreen,
                  fontSize: 13.5,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
          ),
          const SizedBox(height: 8),
        ],
        _buildLoginButton(),
      ],
    );
  }

  // ============================================================
  // LOGIN PANEL
  // ============================================================

  Widget _buildLoginPanel() {
    return Container(
      color: const Color(0xFFFFFEFC),
      padding: const EdgeInsets.fromLTRB(22, 24, 22, 18),
      child: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            _buildLogoBadge(size: 72),
            const SizedBox(height: 16),
            const Text(
              'Welcome Back',
              textAlign: TextAlign.center,
              style: TextStyle(
                color: darkGreen,
                fontSize: 24,
                fontWeight: FontWeight.w900,
              ),
            ),
            const SizedBox(height: 6),
            const Text(
              'Login to your Sangam Dairy account',
              textAlign: TextAlign.center,
              style: TextStyle(
                color: Color(0xFF78869A),
                fontSize: 14,
              ),
            ),
            const SizedBox(height: 22),
            _buildFormContent(),
            const SizedBox(height: 20),
            _buildOrDivider(),
            const SizedBox(height: 16),
            if (_showAppleLogin)
              Row(
                children: [
                  Expanded(child: _buildGoogleButton()),
                  const SizedBox(width: 12),
                  Expanded(child: _buildAppleButton()),
                ],
              )
            else
              _buildGoogleButton(),
            const SizedBox(height: 20),
            _buildSignupRow(),
            const SizedBox(height: 14),
            _buildTerms(),
          ],
        ),
      ),
    );
  }

  // ============================================================
  // MOBILE
  // ============================================================

  Widget _buildMobileLayout() {
    return Stack(
      fit: StackFit.expand,
      children: [
        Image.asset(
          'assets/images/sangam_farm.png',
          fit: BoxFit.cover,
          errorBuilder: (_, __, ___) => const ColoredBox(color: Color(0xFFDCEEFF)),
        ),
        Container(
          color: const Color(0xFF173B68).withValues(alpha: 0.16),
        ),
        SafeArea(
          child: Center(
            child: SingleChildScrollView(
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
              child: ConstrainedBox(
                constraints: const BoxConstraints(maxWidth: 420),
                child: Container(
                  clipBehavior: Clip.antiAlias,
                  decoration: BoxDecoration(
                    color: const Color(0xFFFFFEFC),
                    borderRadius: BorderRadius.circular(24),
                    boxShadow: [
                      BoxShadow(
                        color: const Color(0xFF173B68).withValues(alpha: 0.18),
                        blurRadius: 26,
                        offset: const Offset(0, 12),
                      ),
                    ],
                  ),
                  child: _buildLoginPanel(),
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }

  // ============================================================
  // BRAND LOGO
  // ============================================================

  Widget _buildBrandLogo({
    required bool light,
    required double size,
  }) {
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Container(
          width: size,
          height: size,
          padding: const EdgeInsets.all(5),
          decoration: BoxDecoration(
            color: light
                ? Colors.white
                : primaryGreen,
            borderRadius: BorderRadius.circular(18),
            border: light
                ? Border.all(
              color: orange,
              width: 2,
            )
                : null,
            boxShadow: [
              BoxShadow(
                color: Colors.black.withValues(
                  alpha: 0.10,
                ),
                blurRadius: 14,
                offset: const Offset(0, 7),
              ),
            ],
          ),
          child: ClipRRect(
            borderRadius: BorderRadius.circular(13),
            child: Image.asset(
              'assets/images/sangam_logo.png',
              fit: BoxFit.contain,
              errorBuilder: (
                  BuildContext context,
                  Object error,
                  StackTrace? stackTrace,
                  ) {
                return Icon(
                  Icons.water_drop_rounded,
                  color: light
                      ? primaryGreen
                      : Colors.white,
                  size: size * 0.48,
                );
              },
            ),
          ),
        ),
        const SizedBox(width: 18),
        Column(
          crossAxisAlignment:
          CrossAxisAlignment.start,
          children: [
            Text(
              'SANGAM',
              style: TextStyle(
                color: light
                    ? Colors.white
                    : darkGreen,
                fontSize: 25,
                letterSpacing: 1.5,
                fontWeight: FontWeight.w900,
              ),
            ),
            Text(
              'DAIRY',
              style: TextStyle(
                color: light
                    ? Colors.white
                    : primaryGreen,
                fontSize: 11,
                letterSpacing: 3.5,
                fontWeight: FontWeight.w800,
              ),
            ),
            const SizedBox(height: 3),
            Text(
              'FARM FRESH. PURE ALWAYS.',
              style: TextStyle(
                color: light
                    ? orange
                    : primaryGreen,
                fontSize: 8,
                letterSpacing: 0.5,
                fontWeight: FontWeight.w800,
              ),
            ),
          ],
        ),
      ],
    );
  }

  // ============================================================
  // FIELD LABEL
  // ============================================================

  Widget _buildFieldLabel(String text) {
    return Align(
      alignment: Alignment.centerLeft,
      child: Text(
        text,
        style: const TextStyle(
          color: darkGreen,
          fontSize: 14,
          fontWeight: FontWeight.w800,
        ),
      ),
    );
  }

  // ============================================================
  // EMAIL FIELD
  // ============================================================

  Widget _buildEmailField() {
    return TextField(
      controller: _emailController,
      focusNode: _emailFocusNode,
      keyboardType: TextInputType.emailAddress,
      textInputAction: TextInputAction.send,
      autofillHints: const [AutofillHints.email],
      onSubmitted: (_) => _login(),
      decoration: InputDecoration(
        hintText: 'Enter your email',
        hintStyle: const TextStyle(
          color: Colors.black26,
          fontSize: 15,
        ),
        prefixIcon: const Icon(
          Icons.mail_outline_rounded,
          color: primaryGreen,
        ),
        filled: true,
        fillColor: Colors.white,
        contentPadding:
        const EdgeInsets.symmetric(
          horizontal: 18,
          vertical: 17,
        ),
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(
            color: Color(0xFFD9E5F2),
          ),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(
            color: Color(0xFFD9E5F2),
            width: 1.4,
          ),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(
            color: primaryGreen,
            width: 2,
          ),
        ),
      ),
    );
  }

  // ============================================================
  // PASSWORD FIELD
  // ============================================================

  Widget _buildPasswordField() {
    return TextField(
      controller: _passwordController,
      focusNode: _passwordFocusNode,
      obscureText: _obscurePassword,
      textInputAction: TextInputAction.done,
      autofillHints: const [AutofillHints.password],
      onSubmitted: (_) => _loginWithMobilePassword(),
      decoration: InputDecoration(
        hintText: 'Enter your password',
        hintStyle: const TextStyle(
          color: Colors.black26,
          fontSize: 15,
        ),
        prefixIcon: const Icon(
          Icons.lock_outline_rounded,
          color: primaryGreen,
        ),
        suffixIcon: IconButton(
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
            color: Colors.black38,
          ),
        ),
        filled: true,
        fillColor: Colors.white,
        contentPadding:
        const EdgeInsets.symmetric(
          horizontal: 18,
          vertical: 17,
        ),
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(
            color: Color(0xFFD9E5F2),
          ),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(
            color: Color(0xFFD9E5F2),
            width: 1.4,
          ),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(14),
          borderSide: const BorderSide(
            color: primaryGreen,
            width: 2,
          ),
        ),
      ),
    );
  }

  // ============================================================
  // LOGIN BUTTON
  // ============================================================

  Widget _buildLoginButton() {
    final bool isMobileMode = _loginMode == 1;
    return SizedBox(
      width: double.infinity,
      height: 54,
      child: ElevatedButton(
        onPressed: _isLoading
            ? null
            : (isMobileMode ? _loginWithMobilePassword : _login),
        style: ElevatedButton.styleFrom(
          backgroundColor: primaryGreen,
          foregroundColor: Colors.white,
          disabledBackgroundColor:
          primaryGreen.withValues(alpha: 0.55),
          elevation: 4,
          shadowColor:
          primaryGreen.withValues(alpha: 0.30),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
          ),
        ),
        child: _isLoading
            ? const SizedBox(
          width: 23,
          height: 23,
          child: CircularProgressIndicator(
            strokeWidth: 2.5,
            color: Colors.white,
          ),
        )
            : Row(
          mainAxisAlignment:
          MainAxisAlignment.center,
          children: [
            Text(
              isMobileMode ? 'Login' : 'Send OTP',
              style: const TextStyle(
                fontSize: 16,
                fontWeight: FontWeight.w800,
              ),
            ),
            const SizedBox(width: 12),
            const Icon(
              Icons.arrow_forward_rounded,
              size: 22,
            ),
          ],
        ),
      ),
    );
  }

  // ============================================================
  // OR DIVIDER
  // ============================================================

  Widget _buildOrDivider() {
    return Row(
      children: [
        const Expanded(
          child: Divider(
            color: Color(0xFFDCE6F0),
          ),
        ),
        Padding(
          padding:
          const EdgeInsets.symmetric(
            horizontal: 14,
          ),
          child: Text(
            'OR CONTINUE WITH',
            style: TextStyle(
              color: Colors.black.withValues(
                alpha: 0.45,
              ),
              fontSize: 11,
              fontWeight: FontWeight.w800,
              letterSpacing: 0.4,
            ),
          ),
        ),
        const Expanded(
          child: Divider(
            color: Color(0xFFDCE6F0),
          ),
        ),
      ],
    );
  }

  // ============================================================
  // GOOGLE BUTTON
  // ============================================================

  Widget _buildGoogleButton() {
    if (kIsWeb) {
      return SizedBox(
        height: 42,
        child: renderGoogleWebButton(),
      );
    }

    return SizedBox(
      width: double.infinity,
      height: 52,
      child: OutlinedButton(
        onPressed: _isGoogleLoading ? null : _googleLogin,
        style: OutlinedButton.styleFrom(
          backgroundColor: Colors.white,
          foregroundColor: darkGreen,
          side: const BorderSide(
            color: Color(0xFFD9E5F2),
            width: 1.3,
          ),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
          ),
        ),
        child: _isGoogleLoading
            ? const SizedBox(
          width: 21,
          height: 21,
          child: CircularProgressIndicator(
            strokeWidth: 2,
            color: primaryGreen,
          ),
        )
            : const Row(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            GoogleLogo(),
            SizedBox(width: 10),
            Text(
              'Continue with Google',
              style: TextStyle(
                color: darkGreen,
                fontSize: 14,
                fontWeight: FontWeight.w700,
              ),
            ),
          ],
        ),
      ),
    );
  }

  // ============================================================
  // APPLE BUTTON
  // ============================================================

  Widget _buildAppleButton() {
    return SizedBox(
      height: 52,
      child: OutlinedButton(
        onPressed:
        _isAppleLoading ? null : _appleLogin,
        style: OutlinedButton.styleFrom(
          backgroundColor: Colors.white,
          foregroundColor: darkGreen,
          side: const BorderSide(
            color: Color(0xFFD9E5F2),
            width: 1.3,
          ),
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(14),
          ),
        ),
        child: _isAppleLoading
            ? const SizedBox(
          width: 21,
          height: 21,
          child: CircularProgressIndicator(
            strokeWidth: 2,
            color: primaryGreen,
          ),
        )
            : const Row(
          mainAxisAlignment:
          MainAxisAlignment.center,
          children: [
            Icon(
              Icons.apple,
              color: Colors.black,
              size: 23,
            ),
            SizedBox(width: 10),
            Text(
              'Apple',
              style: TextStyle(
                color: darkGreen,
                fontSize: 14,
                fontWeight: FontWeight.w700,
              ),
            ),
          ],
        ),
      ),
    );
  }

  // ============================================================
  // SIGNUP CARD
  // ============================================================

  Widget _buildSignupRow() {
    return Row(
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        const Text(
          'New to Sangam?',
          style: TextStyle(
            color: Color(0xFF5F6B7A),
            fontSize: 14.5,
            fontWeight: FontWeight.w500,
          ),
        ),
        TextButton(
          onPressed: _openSignup,
          style: TextButton.styleFrom(
            foregroundColor: primaryGreen,
            padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 10),
            minimumSize: const Size(48, 44),
          ),
          child: const Text(
            'Create account',
            style: TextStyle(
              fontSize: 14.5,
              fontWeight: FontWeight.w900,
            ),
          ),
        ),
      ],
    );
  }

  // ============================================================
  // LOGO BADGE (same style as the splash screen)
  // ============================================================

  Widget _buildLogoBadge({required double size}) {
    return Container(
      width: size,
      height: size,
      padding: EdgeInsets.all(size * 0.1),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(size * 0.24),
        border: Border.all(color: orange, width: 2.5),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: 0.10),
            blurRadius: 16,
            offset: const Offset(0, 6),
          ),
        ],
      ),
      child: Image.asset(
        'assets/images/sangam_logo.png',
        fit: BoxFit.contain,
        errorBuilder: (_, _, _) => const Icon(
          Icons.water_drop_rounded,
          color: primaryGreen,
        ),
      ),
    );
  }

  // ============================================================
  // TERMS
  // ============================================================

  Widget _buildTerms() {
    return Wrap(
      alignment: WrapAlignment.center,
      children: [
        const Text(
          'By continuing, you agree to our ',
          style: TextStyle(
            color: Colors.black45,
            fontSize: 11.5,
          ),
        ),
        GestureDetector(
          onTap: _showTerms,
          child: const Text(
            'Terms & Conditions',
            style: TextStyle(
              color: primaryGreen,
              fontSize: 11.5,
              fontWeight: FontWeight.w800,
            ),
          ),
        ),
        const Text(
          ' and ',
          style: TextStyle(
            color: Colors.black45,
            fontSize: 11.5,
          ),
        ),
        GestureDetector(
          onTap: _showPrivacy,
          child: const Text(
            'Privacy Policy',
            style: TextStyle(
              color: primaryGreen,
              fontSize: 11.5,
              fontWeight: FontWeight.w800,
            ),
          ),
        ),
      ],
    );
  }
}

// ============================================================
// TRUST ITEM
// ============================================================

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
    return Row(
      children: [
        Container(
          width: 40,
          height: 40,
          decoration: BoxDecoration(
            color: Colors.white.withValues(
              alpha: 0.15,
            ),
            shape: BoxShape.circle,
          ),
          child: Icon(
            icon,
            color: Colors.white,
            size: 20,
          ),
        ),
        const SizedBox(width: 9),
        Expanded(
          child: Column(
            crossAxisAlignment:
            CrossAxisAlignment.start,
            children: [
              Text(
                title,
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 12,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                subtitle,
                style: const TextStyle(
                  color: Colors.white70,
                  fontSize: 9,
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

// ============================================================
// GOOGLE LOGO
// ============================================================

class GoogleLogo extends StatelessWidget {
  const GoogleLogo({super.key});

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 24,
      height: 24,
      child: CustomPaint(
        painter: _GoogleLogoPainter(),
      ),
    );
  }
}

// ============================================================
// GOOGLE LOGO PAINTER
// ============================================================

class _GoogleLogoPainter extends CustomPainter {
  @override
  void paint(
      Canvas canvas,
      Size size,
      ) {
    final double w = size.width;

    final double h = size.height;

    final Paint paint = Paint()
      ..style = PaintingStyle.stroke
      ..strokeWidth = w * 0.18
      ..strokeCap = StrokeCap.butt;

    final Rect rect = Rect.fromLTWH(
      w * 0.10,
      h * 0.10,
      w * 0.80,
      h * 0.80,
    );

    // BLUE

    paint.color = const Color(0xFF4285F4);

    canvas.drawArc(
      rect,
      -0.20,
      1.55,
      false,
      paint,
    );

    // RED

    paint.color = const Color(0xFFEA4335);

    canvas.drawArc(
      rect,
      -2.95,
      1.65,
      false,
      paint,
    );

    // YELLOW

    paint.color = const Color(0xFFFBBC05);

    canvas.drawArc(
      rect,
      2.30,
      1.05,
      false,
      paint,
    );

    // GREEN

    paint.color = const Color(0xFF34A853);

    canvas.drawArc(
      rect,
      1.15,
      1.20,
      false,
      paint,
    );

    // BLUE HORIZONTAL BAR

    paint.color = const Color(0xFF4285F4);

    paint.style = PaintingStyle.fill;

    canvas.drawRect(
      Rect.fromLTWH(
        w * 0.48,
        h * 0.43,
        w * 0.38,
        h * 0.18,
      ),
      paint,
    );
  }

  @override
  bool shouldRepaint(
      covariant CustomPainter oldDelegate,
      ) {
    return false;
  }
}
