import 'package:flutter/material.dart';
import 'category_products_screen.dart';

class CategoriesScreen extends StatelessWidget {
  const CategoriesScreen({super.key});

  static const Color primaryGreen = Color(0xFF7C6BC4);
  static const Color darkGreen = Color(0xFF39445C);
  static const Color lightGreen = Color(0xFFF1EEFA);
  static const Color pageBackground = Color(0xFFF8F9FC);
  static const Color orange = Color(0xFFFFA916);
  static const Color textGrey = Color(0xFF69736B);

  static const List<Map<String, String>> categories = [
    {
      'name': 'Milk',
      'image': 'assets/images/milk/fcm_gold_plus_milk.png',
    },
    {
      'name': 'Milk Products',
      'image': 'assets/images/milkproducts/full_cream_milk.png',
    },
    {
      'name': 'Sweets',
      'image': 'assets/images/sweets/sangam_sweet_pack.png',
    },
    {
      'name': 'Drinks',
      'image': 'assets/images/drinks/mango_magic.png',
    },
    {
      'name': 'Savories',
      'image': 'assets/images/savories/corn_flakes.png',
    },
    {
      'name': 'Spices',
      'image': 'assets/images/spieces/chilli_powder.png',
    },
    {
      'name': 'Other Products',
      'image': 'assets/images/other_products/badam_powder.png',
    },
  ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: pageBackground,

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
          onPressed: () => Navigator.of(context).maybePop(),
          icon: const Icon(
            Icons.arrow_back_rounded,
            color: Color(0xFF6655A8),
            size: 25,
          ),
        ),
        title: const Text(
          'Categories',
          style: TextStyle(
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
          // ------------------------------------------------------------
          // EXISTING CATEGORY GRID
          // ------------------------------------------------------------
          _buildCategoryGrid(context),
        ],
      ),
    );
  }

  Widget _buildCategoryGrid(BuildContext context) {
    return LayoutBuilder(
      builder: (
          BuildContext context,
          BoxConstraints constraints,
          ) {
        int crossAxisCount;

        if (constraints.maxWidth >= 1200) {
          crossAxisCount = 5;
        } else if (constraints.maxWidth >= 900) {
          crossAxisCount = 4;
        } else if (constraints.maxWidth >= 600) {
          crossAxisCount = 3;
        } else {
          crossAxisCount = 2;
        }

        return GridView.builder(
          padding: const EdgeInsets.all(10),
          itemCount: categories.length,
          gridDelegate:
          SliverGridDelegateWithFixedCrossAxisCount(
            crossAxisCount: crossAxisCount,
            crossAxisSpacing: 12,
            mainAxisSpacing: 12,
            childAspectRatio:
            constraints.maxWidth >= 900
                ? 1.14
                : 1.02,
          ),
          itemBuilder: (
              BuildContext context,
              int index,
              ) {
            final Map<String, String> category =
            categories[index];

            return _buildCategoryCard(
              context,
              category,
            );
          },
        );
      },
    );
  }

  Widget _buildCategoryCard(
      BuildContext context,
      Map<String, String> category,
      ) {
    final String name = category['name'] ?? '';
    final String image = category['image'] ?? '';

    return Material(
      color: Colors.transparent,
      child: InkWell(
        borderRadius: BorderRadius.circular(17),
        onTap: () {
          Navigator.push(
            context,
            MaterialPageRoute(
              builder: (_) => CategoryProductsScreen(
                categoryName: name,
              ),
            ),
          );
        },
        child: Container(
          decoration: BoxDecoration(
            color: Colors.white.withValues(alpha: 0.96),
            borderRadius: BorderRadius.circular(17),
            border: Border.all(
              color: const Color(0xFFE8EAF1),
              width: 1,
            ),
            boxShadow: const [
              BoxShadow(
                color: Color(0x12000000),
                blurRadius: 14,
                offset: Offset(0, 6),
              ),
            ],
          ),
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Expanded(
                  child: Container(
                    width: double.infinity,
                    decoration: BoxDecoration(
                      color: lightGreen,
                      borderRadius: BorderRadius.circular(13),
                    ),
                    child: Padding(
                      padding: const EdgeInsets.all(8),
                      child: Image.asset(
                        image,
                        fit: BoxFit.contain,
                        errorBuilder: (
                            BuildContext context,
                            Object error,
                            StackTrace? stackTrace,
                            ) {
                          return const Icon(
                            Icons.image_not_supported_outlined,
                            color: primaryGreen,
                            size: 42,
                          );
                        },
                      ),
                    ),
                  ),
                ),

                const SizedBox(height: 8),

                Text(
                  name,
                  maxLines: 2,
                  overflow: TextOverflow.ellipsis,
                  style: const TextStyle(
                    color: darkGreen,
                    fontSize: 15,
                    fontWeight: FontWeight.w800,
                    height: 1.15,
                  ),
                ),

                const SizedBox(height: 6),

                Row(
                  children: [
                    Expanded(
                      child: Text(
                        'View Products',
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: primaryGreen,
                          fontSize: 12,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                    Container(
                      width: 30,
                      height: 30,
                      decoration: BoxDecoration(
                        color: primaryGreen,
                        borderRadius: BorderRadius.circular(9),
                      ),
                      child: const Icon(
                        Icons.arrow_forward_rounded,
                        color: Colors.white,
                        size: 16,
                      ),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
