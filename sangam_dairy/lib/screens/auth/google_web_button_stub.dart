import 'package:flutter/widgets.dart';

/// Android, iOS and desktop builds: the Google web button is never shown.
/// Mobile uses GoogleSignIn.instance.authenticate() instead.
Widget renderGoogleWebButton() => const SizedBox.shrink();
