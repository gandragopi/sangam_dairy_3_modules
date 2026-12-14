import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'package:shared_preferences/shared_preferences.dart';

import '../home/home_screen.dart';
import 'splash_screen.dart';

/// First screen of the app: shows the Sangam logo for 2 seconds,
/// then fades into the "Get Started" splash screen.
class LogoScreen extends StatefulWidget {
  const LogoScreen({super.key});

  @override
  State<LogoScreen> createState() => _LogoScreenState();
}

class _LogoScreenState extends State<LogoScreen>
    with SingleTickerProviderStateMixin {
  static const Color darkGreen = Color(0xFF087A35);
  static const Color orange = Color(0xFFFFAE18);

  static const Duration _displayTime = Duration(seconds: 2);
  static const String _logoPath = 'assets/images/sangam_logo.png';

  late final AnimationController _controller;
  late final Animation<double> _fade;
  late final Animation<double> _scale;

  Timer? _timer;
  bool _imagesPrecached = false;

  @override
  void initState() {
    super.initState();

    _controller = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 700),
    );

    _fade = CurvedAnimation(parent: _controller, curve: Curves.easeOut);

    _scale = Tween<double>(
      begin: 0.85,
      end: 1.0,
    ).animate(CurvedAnimation(parent: _controller, curve: Curves.easeOutBack));
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();

    if (!_imagesPrecached) {
      _imagesPrecached = true;
      _showLogo();
    }
  }

  /// Loads the logo first, then starts the animation and the 2-second
  /// timer once the logo is actually on screen. Starting the timer earlier
  /// lets slow devices (or debug builds) skip the logo entirely.
  Future<void> _showLogo() async {
    try {
      await precacheImage(const AssetImage(_logoPath), context);
    } catch (_) {
      // The errorBuilder shows a fallback icon instead.
    }

    if (!mounted) {
      return;
    }

    _controller.forward();

    await WidgetsBinding.instance.endOfFrame;

    if (!mounted) {
      return;
    }

    _timer = Timer(_displayTime, _goToSplash);

    // Load the next screen's banner images while the logo is showing,
    // so the "Get Started" screen appears without image pop-in.
    for (final path in const [
      'assets/images/sangam_farm.png',
      'assets/images/sangam_milk_collection.png',
      'assets/images/sangam_dairy_products.png',
    ]) {
      precacheImage(AssetImage(path), context).catchError((_) {});
    }
  }

  // Logged-in users go straight to Home; everyone else sees the
  // Get Started screen and then login.
  Future<void> _goToSplash() async {
    final prefs = await SharedPreferences.getInstance();
    final bool isLoggedIn = prefs.getBool('sangam_is_logged_in') ?? false;

    if (!mounted) {
      return;
    }

    Navigator.of(context).pushReplacement(
      PageRouteBuilder(
        transitionDuration: const Duration(milliseconds: 500),
        pageBuilder: (_, _, _) =>
            isLoggedIn ? const HomeScreen() : const SplashScreen(),
        transitionsBuilder: (_, animation, _, child) {
          return FadeTransition(opacity: animation, child: child);
        },
      ),
    );
  }

  @override
  void dispose() {
    _timer?.cancel();
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    // Dark status-bar icons so they stay visible on the white background.
    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: SystemUiOverlayStyle.dark.copyWith(
        statusBarColor: Colors.transparent,
      ),
      child: Scaffold(
        backgroundColor: Colors.white,
        body: Center(
          child: FadeTransition(
            opacity: _fade,
            child: ScaleTransition(
              scale: _scale,
              child: Container(
                width: 160,
                height: 160,
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(36),
                  border: Border.all(color: orange, width: 3),
                  boxShadow: [
                    BoxShadow(
                      color: Colors.black.withValues(alpha: 0.12),
                      blurRadius: 24,
                      offset: const Offset(0, 10),
                    ),
                  ],
                ),
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(26),
                  child: Image.asset(
                    _logoPath,
                    fit: BoxFit.contain,
                    errorBuilder: (context, error, stackTrace) {
                      return const Icon(
                        Icons.water_drop_rounded,
                        color: darkGreen,
                        size: 72,
                      );
                    },
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
