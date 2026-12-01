class DashboardSummary {
  final int totalCustomers;
  final int activeCustomers;
  final int totalProducts;
  final int activeProducts;
  final int totalOrders;
  final int pendingOrders;
  final int deliveredOrders;
  final int cancelledOrders;
  final int paidOrders;
  final double totalPaidOrderValue;

  DashboardSummary({
    required this.totalCustomers,
    required this.activeCustomers,
    required this.totalProducts,
    required this.activeProducts,
    required this.totalOrders,
    required this.pendingOrders,
    required this.deliveredOrders,
    required this.cancelledOrders,
    required this.paidOrders,
    required this.totalPaidOrderValue,
  });

  factory DashboardSummary.fromJson(Map<String, dynamic> json) {
    return DashboardSummary(
      totalCustomers: (json['totalCustomers'] as num?)?.toInt() ?? 0,
      activeCustomers: (json['activeCustomers'] as num?)?.toInt() ?? 0,
      totalProducts: (json['totalProducts'] as num?)?.toInt() ?? 0,
      activeProducts: (json['activeProducts'] as num?)?.toInt() ?? 0,
      totalOrders: (json['totalOrders'] as num?)?.toInt() ?? 0,
      pendingOrders: (json['pendingOrders'] as num?)?.toInt() ?? 0,
      deliveredOrders: (json['deliveredOrders'] as num?)?.toInt() ?? 0,
      cancelledOrders: (json['cancelledOrders'] as num?)?.toInt() ?? 0,
      paidOrders: (json['paidOrders'] as num?)?.toInt() ?? 0,
      totalPaidOrderValue:
          (json['totalPaidOrderValue'] as num?)?.toDouble() ?? 0,
    );
  }
}

class DailySales {
  final String date;
  final int orderCount;
  final int paidOrderCount;
  final double paidOrderValue;

  DailySales({
    required this.date,
    required this.orderCount,
    required this.paidOrderCount,
    required this.paidOrderValue,
  });

  factory DailySales.fromJson(Map<String, dynamic> json) {
    return DailySales(
      date: json['date']?.toString() ?? '',
      orderCount: (json['orderCount'] as num?)?.toInt() ?? 0,
      paidOrderCount: (json['paidOrderCount'] as num?)?.toInt() ?? 0,
      paidOrderValue: (json['paidOrderValue'] as num?)?.toDouble() ?? 0,
    );
  }
}

class SalesOverview {
  final String startDate;
  final String endDate;
  final int days;
  final int totalOrders;
  final int paidOrders;
  final double totalPaidOrderValue;
  final List<DailySales> dailySales;

  SalesOverview({
    required this.startDate,
    required this.endDate,
    required this.days,
    required this.totalOrders,
    required this.paidOrders,
    required this.totalPaidOrderValue,
    required this.dailySales,
  });

  factory SalesOverview.fromJson(Map<String, dynamic> json) {
    return SalesOverview(
      startDate: json['startDate']?.toString() ?? '',
      endDate: json['endDate']?.toString() ?? '',
      days: (json['days'] as num?)?.toInt() ?? 0,
      totalOrders: (json['totalOrders'] as num?)?.toInt() ?? 0,
      paidOrders: (json['paidOrders'] as num?)?.toInt() ?? 0,
      totalPaidOrderValue:
          (json['totalPaidOrderValue'] as num?)?.toDouble() ?? 0,
      dailySales: (json['dailySales'] as List<dynamic>? ?? [])
          .map(
            (item) =>
                DailySales.fromJson(Map<String, dynamic>.from(item as Map)),
          )
          .toList(),
    );
  }
}

class DashboardRecentOrder {
  final String id;
  final String customerName;
  final double totalAmount;
  final String status;
  final String paymentStatus;
  final DateTime? createdAt;

  DashboardRecentOrder({
    required this.id,
    required this.customerName,
    required this.totalAmount,
    required this.status,
    required this.paymentStatus,
    required this.createdAt,
  });

  factory DashboardRecentOrder.fromJson(Map<String, dynamic> json) {
    return DashboardRecentOrder(
      id: json['id']?.toString() ?? '',
      customerName: json['customerName']?.toString() ?? '',
      totalAmount: (json['totalAmount'] as num?)?.toDouble() ?? 0,
      status: json['status']?.toString() ?? 'Pending',
      paymentStatus: json['paymentStatus']?.toString() ?? 'Pending',
      createdAt: json['createdAt'] == null
          ? null
          : DateTime.tryParse(json['createdAt'].toString()),
    );
  }
}
