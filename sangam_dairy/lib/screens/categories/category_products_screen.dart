import 'package:flutter/material.dart';

import '../../services/product_api_service.dart';
import '../product/product_details_screen.dart';

class CategoryProductsScreen extends StatefulWidget {
  const CategoryProductsScreen({
    super.key,
    required this.categoryName,
  });

  final String categoryName;

  @override
  State<CategoryProductsScreen> createState() =>
      _CategoryProductsScreenState();
}

class _CategoryProductsScreenState
    extends State<CategoryProductsScreen> {

  static const Color primaryGreen = Color(0xFF8878C9);
  static const Color darkGreen = Color(0xFF39445C);
  static const Color pageBackground = Color(0xFFF7F7FA);

  List<Map<String, dynamic>> products = [];

  bool isLoading = true;
  String? errorMessage;

  @override
  void initState() {
    super.initState();
    _loadCategoryProducts();
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _loadCategoryProducts();
  }

  // ==========================================================
  // LOAD PRODUCTS FROM BACKEND
  // ==========================================================

  Future<void> _loadCategoryProducts() async {
    if (!mounted) return;

    setState(() {
      isLoading = true;
      errorMessage = null;
    });

    try {
      final List<Map<String, dynamic>> loadedProducts =
      await ProductApiService.getProductsByCategory(
        widget.categoryName,
      );

      if (!mounted) return;

      setState(() {
        products = loadedProducts
            .where(ProductApiService.isActiveProduct)
            .toList();

        isLoading = false;
      });
    } catch (e) {
      if (!mounted) return;

      setState(() {
        products = [];
        isLoading = false;
        errorMessage = e.toString();
      });
    }
  }

  // ==========================================================
  // BUILD SCREEN
  // ==========================================================

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: pageBackground,

      // ========================================================
      // APP BAR
      // ========================================================

      appBar: AppBar(
        elevation: 0,
        toolbarHeight: 72,
        backgroundColor: const Color(0xFFEDE8FA),
        foregroundColor: darkGreen,
        automaticallyImplyLeading: false,
        centerTitle: true,
        leadingWidth: 64,
        leading: IconButton(
          tooltip: 'Back',
          onPressed: () => Navigator.pop(context),
          icon: const Icon(
            Icons.arrow_back_rounded,
            color: Color(0xFF6655A8),
            size: 25,
          ),
        ),
        title: Text(
          widget.categoryName,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: const TextStyle(
            color: Color(0xFF39445C),
            fontSize: 20,
            fontWeight: FontWeight.w900,
            letterSpacing: 0.1,
          ),
        ),
        actions: [
          Padding(
            padding: const EdgeInsets.only(right: 16),
            child: Container(
              width: 44,
              height: 44,
              padding: const EdgeInsets.all(4),
              decoration: BoxDecoration(
                color: Colors.white,
                borderRadius: BorderRadius.circular(12),
                border: Border.all(color: const Color(0xFFE2DCF3)),
              ),
              child: ClipRRect(
                borderRadius: BorderRadius.circular(9),
                child: Image.asset(
                  'assets/images/sangam_logo.png',
                  fit: BoxFit.contain,
                  errorBuilder: (context, error, stackTrace) =>
                  const Icon(Icons.storefront_rounded,
                      color: Color(0xFF7C6BC4), size: 25),
                ),
              ),
            ),
          ),
        ],
      ),

      body: Stack(
        children: [

          // LOADING

          if (isLoading)
            const Center(
              child: CircularProgressIndicator(
                color: primaryGreen,
              ),
            )

          // ERROR

          else if (errorMessage != null)
            _buildErrorState()

          // EMPTY

          else if (products.isEmpty)
              _buildEmptyState()

            // PRODUCTS

            else
              LayoutBuilder(
                builder: (
                    BuildContext context,
                    BoxConstraints constraints,
                    ) {
                  final double width = constraints.maxWidth;

                  int crossAxisCount;

                  if (width >= 1200) {
                    crossAxisCount = 5;
                  } else if (width >= 900) {
                    crossAxisCount = 4;
                  } else if (width >= 600) {
                    crossAxisCount = 3;
                  } else {
                    crossAxisCount = 2;
                  }

                  return GridView.builder(
                    padding: const EdgeInsets.fromLTRB(
                      16,
                      18,
                      16,
                      30,
                    ),

                    itemCount: products.length,

                    gridDelegate:
                    SliverGridDelegateWithFixedCrossAxisCount(
                      crossAxisCount: crossAxisCount,
                      crossAxisSpacing: 10,
                      mainAxisSpacing: 12,
                      childAspectRatio:
                      width >= 600 ? 0.78 : 0.72,
                    ),

                    itemBuilder: (
                        BuildContext context,
                        int index,
                        ) {
                      final Map<String, dynamic> product =
                      products[index];

                      return _CategoryProductCard(
                        product: product,
                        onTap: () {
                          Navigator.push(
                            context,
                            MaterialPageRoute(
                              builder: (context) {
                                return ProductDetailsScreen(
                                  product: product,
                                );
                              },
                            ),
                          );
                        },
                      );
                    },
                  );
                },
              ),
        ],
      ),
    );
  }

  // ==========================================================
  // ERROR STATE
  // ==========================================================

  Widget _buildErrorState() {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [

            Icon(
              Icons.cloud_off_rounded,
              size: 60,
              color: primaryGreen.withValues(alpha: 0.45),
            ),

            const SizedBox(height: 14),

            const Text(
              'Unable to load products',
              textAlign: TextAlign.center,
              style: TextStyle(
                color: darkGreen,
                fontSize: 18,
                fontWeight: FontWeight.w800,
              ),
            ),

            const SizedBox(height: 8),

            const Text(
              'Please check your backend connection.',
              textAlign: TextAlign.center,
              style: TextStyle(
                color: Colors.grey,
                fontSize: 13,
              ),
            ),

            const SizedBox(height: 18),

            ElevatedButton.icon(
              onPressed: _loadCategoryProducts,
              style: ElevatedButton.styleFrom(
                backgroundColor: primaryGreen,
                foregroundColor: Colors.white,
                elevation: 0,
              ),
              icon: const Icon(
                Icons.refresh_rounded,
              ),
              label: const Text(
                'Retry',
                style: TextStyle(
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }

  // ==========================================================
  // EMPTY STATE
  // ==========================================================

  Widget _buildEmptyState() {
    return Center(
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [

          Icon(
            Icons.inventory_2_outlined,
            size: 60,
            color: primaryGreen.withValues(alpha: 0.45),
          ),

          const SizedBox(height: 14),

          const Text(
            'No products available',
            style: TextStyle(
              color: darkGreen,
              fontSize: 18,
              fontWeight: FontWeight.w800,
            ),
          ),
        ],
      ),
    );
  }
}

// ============================================================================
// CATEGORY PRODUCT CARD
// ============================================================================

class _CategoryProductCard extends StatelessWidget {
  const _CategoryProductCard({
    required this.product,
    required this.onTap,
  });

  final Map<String, dynamic> product;
  final VoidCallback onTap;

  static const Color primaryGreen = Color(0xFF8878C9);
  static const Color darkGreen = Color(0xFF39445C);

  // ==========================================================
  // DISPLAY IMAGE
  // ==========================================================

  String _getDisplayImage() {
    final dynamic variantsData = product['variants'];

    if (variantsData is List && variantsData.isNotEmpty) {
      for (final variant in variantsData) {
        if (variant is Map) {
          final dynamic variantImage = variant['image'];

          if (variantImage != null &&
              variantImage.toString().trim().isNotEmpty) {
            return variantImage.toString();
          }
        }
      }
    }

    return product['image']?.toString() ?? '';
  }

  // ==========================================================
  // BUILD PRODUCT CARD
  // ==========================================================

  @override
  Widget build(BuildContext context) {

    final String name =
        product['name']?.toString() ?? '';

    final String image = _getDisplayImage();

    final String packSize =
        product['packSize']?.toString() ?? '';

    final num price = product['price'] is num
        ? product['price'] as num
        : num.tryParse(
      product['price']?.toString() ?? '',
    ) ??
        0;

    return Material(
      color: Colors.white,
      borderRadius: BorderRadius.circular(15),

      child: InkWell(
        onTap: onTap,
        borderRadius: BorderRadius.circular(15),

        child: Container(
          padding: const EdgeInsets.all(7),

          decoration: BoxDecoration(
            color: Colors.white,
            borderRadius: BorderRadius.circular(15),

            border: Border.all(
              color: const Color(0xFFE8EAF1),
            ),

            boxShadow: const [
              BoxShadow(
                color: Color(0x0A000000),
                blurRadius: 7,
                offset: Offset(0, 3),
              ),
            ],
          ),

          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,

            children: [

              // ==================================================
              // PRODUCT IMAGE
              // ==================================================

              Expanded(
                child: Container(
                  width: double.infinity,
                  padding: const EdgeInsets.all(7),

                  decoration: BoxDecoration(
                    color: const Color(0xFFF5F6FA),
                    borderRadius: BorderRadius.circular(11),
                  ),

                  child: image.isEmpty
                      ? const Center(
                    child: Icon(
                      Icons.image_not_supported_outlined,
                      color: Colors.grey,
                      size: 32,
                    ),
                  )
                      : Image.asset(
                    image,
                    fit: BoxFit.contain,

                    errorBuilder: (
                        context,
                        error,
                        stackTrace,
                        ) {
                      return const Center(
                        child: Icon(
                          Icons.image_not_supported_outlined,
                          color: Colors.grey,
                          size: 32,
                        ),
                      );
                    },
                  ),
                ),
              ),

              const SizedBox(height: 8),

              // ==================================================
              // PRODUCT NAME
              // ==================================================

              Text(
                name,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,

                style: const TextStyle(
                  color: Color(0xFF39445C),
                  fontSize: 14,
                  fontWeight: FontWeight.w800,
                  height: 1.2,
                ),
              ),

              const SizedBox(height: 4),

              // ==================================================
              // PACK SIZE
              // ==================================================

              Text(
                packSize,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,

                style: const TextStyle(
                  color: Color(0xFF777D89),
                  fontSize: 11,
                  fontWeight: FontWeight.w600,
                ),
              ),

              const SizedBox(height: 6),

              // ==================================================
              // PRICE AND ADD BUTTON
              // ==================================================

              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,

                children: [

                  // PRICE BADGE

                  Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 6,
                    ),

                    decoration: BoxDecoration(
                      color: const Color(0xFFF0ECFA),
                      borderRadius: BorderRadius.circular(7),

                      border: Border.all(
                        color: const Color(0xFFDED6F1),
                      ),
                    ),

                    child: Text(
                      '₹$price',

                      style: const TextStyle(
                        color: Color(0xFF66569F),
                        fontSize: 14,
                        fontWeight: FontWeight.w900,
                      ),
                    ),
                  ),

                  // ADD BUTTON - VISUAL ONLY, AS IN ORIGINAL CODE

                  Container(
                    width: 32,
                    height: 32,

                    decoration: BoxDecoration(
                      color: const Color(0xFFF0ECFA),
                      borderRadius: BorderRadius.circular(8),

                      border: Border.all(
                        color: const Color(0xFFDED6F1),
                      ),
                    ),

                    child: const Icon(
                      Icons.add_rounded,
                      color: Color(0xFF7765B5),
                      size: 18,
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}
