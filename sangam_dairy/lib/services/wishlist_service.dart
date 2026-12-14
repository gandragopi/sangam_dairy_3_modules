import 'dart:convert';

import 'package:shared_preferences/shared_preferences.dart';

import 'cart_service.dart';

class WishlistService {
  // Wishlists used to be saved under this one key for everybody.
  static const String _legacyWishlistKey = 'sangam_dairy_wishlist';

  // ============================================================
  // ONE WISHLIST PER CUSTOMER
  // ============================================================

  /// The preference key for the current customer's wishlist, built from the
  /// same customer key the cart uses. A wishlist saved under the old shared
  /// key is moved to the first customer who opens theirs.
  static Future<String> _wishlistKey(SharedPreferences prefs) async {
    final key = 'sangam_dairy_wishlist_${await CartService.cartKey()}';

    final legacy = prefs.getStringList(_legacyWishlistKey);
    if (legacy != null) {
      if (!prefs.containsKey(key)) {
        await prefs.setStringList(key, legacy);
      }
      await prefs.remove(_legacyWishlistKey);
    }

    return key;
  }

  // ============================================================
  // GET SAVED WISHLIST
  // ============================================================

  static Future<List<Map<String, dynamic>>> getWishlist() async {
    final prefs = await SharedPreferences.getInstance();

    final List<String> savedList =
        prefs.getStringList(await _wishlistKey(prefs)) ?? [];

    return savedList.map((item) {
      final decoded = jsonDecode(item);

      return Map<String, dynamic>.from(decoded);
    }).toList();
  }

  // ============================================================
  // CHECK PRODUCT IS WISHLISTED
  // ============================================================

  static Future<bool> isWishlisted(
      Map<String, dynamic> product,
      ) async {
    final wishlist = await getWishlist();

    final String productName =
        product['name']?.toString() ?? '';

    return wishlist.any(
          (item) => item['name']?.toString() == productName,
    );
  }

  // ============================================================
  // ADD PRODUCT
  // ============================================================

  static Future<void> addToWishlist(
      Map<String, dynamic> product,
      ) async {
    final prefs = await SharedPreferences.getInstance();

    final List<String> savedList =
        prefs.getStringList(await _wishlistKey(prefs)) ?? [];

    final String productName =
        product['name']?.toString() ?? '';

    final bool alreadyExists = savedList.any((item) {
      try {
        final decoded = jsonDecode(item);

        return decoded['name']?.toString() == productName;
      } catch (_) {
        return false;
      }
    });

    if (alreadyExists) {
      return;
    }

    savedList.add(
      jsonEncode(product),
    );

    await prefs.setStringList(
      await _wishlistKey(prefs),
      savedList,
    );
  }

  // ============================================================
  // REMOVE PRODUCT
  // ============================================================

  static Future<void> removeFromWishlist(
      Map<String, dynamic> product,
      ) async {
    final prefs = await SharedPreferences.getInstance();

    final List<String> savedList =
        prefs.getStringList(await _wishlistKey(prefs)) ?? [];

    final String productName =
        product['name']?.toString() ?? '';

    savedList.removeWhere((item) {
      try {
        final decoded = jsonDecode(item);

        return decoded['name']?.toString() == productName;
      } catch (_) {
        return false;
      }
    });

    await prefs.setStringList(
      await _wishlistKey(prefs),
      savedList,
    );
  }

  // ============================================================
  // TOGGLE WISHLIST
  // ============================================================

  static Future<bool> toggleWishlist(
      Map<String, dynamic> product,
      ) async {
    final bool exists =
    await isWishlisted(product);

    if (exists) {
      await removeFromWishlist(product);
      return false;
    }

    await addToWishlist(product);
    return true;
  }

  // ============================================================
  // CLEAR ALL WISHLIST
  // ============================================================

  static Future<void> clearWishlist() async {
    final prefs = await SharedPreferences.getInstance();

    await prefs.remove(await _wishlistKey(prefs));
  }
}
