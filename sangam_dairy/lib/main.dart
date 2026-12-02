
import 'package:flutter/material.dart';
import 'package:flutter/foundation.dart';
import 'package:google_sign_in/google_sign_in.dart';
import 'app.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();

  const String webClientId =
      '583912006043-mvjq6t9ac5o7cortt34hc2ka0hkiaddg.apps.googleusercontent.com';

  const String iosClientId =
      '583912006043-rekd2vfhqb53nu9modhimmtl2uem26se.apps.googleusercontent.com';

  await GoogleSignIn.instance.initialize(
    clientId: kIsWeb
        ? webClientId
        : defaultTargetPlatform == TargetPlatform.iOS
        ? iosClientId
        : null,
    serverClientId: kIsWeb ? null : webClientId,
  );

  runApp(const DairyApp());
}
