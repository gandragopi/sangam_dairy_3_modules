class PaymentRecord {
  final String orderId;
  final String transactionId;
  final String customerName;
  final double amount;
  final String paymentMethod;
  final String paymentCategory;
  final String paymentStatus;
  final String orderStatus;
  final DateTime? orderCreatedAt;
  final String dataSource;
  final bool settlementVerified;

  const PaymentRecord({
    required this.orderId,
    required this.transactionId,
    required this.customerName,
    required this.amount,
    required this.paymentMethod,
    required this.paymentCategory,
    required this.paymentStatus,
    required this.orderStatus,
    required this.orderCreatedAt,
    required this.dataSource,
    required this.settlementVerified,
  });

  factory PaymentRecord.fromJson(Map<String, dynamic> json) {
    return PaymentRecord(
      orderId: json['orderId']?.toString() ?? '',
      transactionId: json['transactionId']?.toString() ?? '',
      customerName: json['customerName']?.toString() ?? '',
      amount: _toDouble(json['amount']),
      paymentMethod: json['paymentMethod']?.toString() ?? '',
      paymentCategory: json['paymentCategory']?.toString() ?? 'OTHER',
      paymentStatus: json['paymentStatus']?.toString() ?? 'OTHER',
      orderStatus: json['orderStatus']?.toString() ?? '',
      orderCreatedAt: _toDateTime(json['orderCreatedAt']),
      dataSource: json['dataSource']?.toString() ?? '',
      settlementVerified: json['settlementVerified'] == true,
    );
  }

  static double _toDouble(dynamic value) {
    if (value is num) return value.toDouble();
    return double.tryParse(value?.toString() ?? '') ?? 0;
  }

  static DateTime? _toDateTime(dynamic value) {
    if (value == null) return null;
    return DateTime.tryParse(value.toString());
  }
}

class PaymentPeriodSummary {
  final int totalOrders;
  final int paidOrders;
  final double paidOrderValue;

  const PaymentPeriodSummary({
    required this.totalOrders,
    required this.paidOrders,
    required this.paidOrderValue,
  });

  factory PaymentPeriodSummary.fromJson(Map<String, dynamic> json) {
    return PaymentPeriodSummary(
      totalOrders: _toInt(json['totalOrders']),
      paidOrders: _toInt(json['paidOrders']),
      paidOrderValue: _toDouble(json['paidOrderValue']),
    );
  }

  static int _toInt(dynamic value) {
    if (value is num) return value.toInt();
    return int.tryParse(value?.toString() ?? '') ?? 0;
  }

  static double _toDouble(dynamic value) {
    if (value is num) return value.toDouble();
    return double.tryParse(value?.toString() ?? '') ?? 0;
  }
}

class PaymentMethodSummary {
  final String method;
  final int totalOrders;
  final int paidOrders;
  final double paidOrderValue;
  final double percentage;

  const PaymentMethodSummary({
    required this.method,
    required this.totalOrders,
    required this.paidOrders,
    required this.paidOrderValue,
    required this.percentage,
  });

  factory PaymentMethodSummary.fromJson(Map<String, dynamic> json) {
    return PaymentMethodSummary(
      method: json['method']?.toString() ?? 'OTHER',
      totalOrders: _toInt(json['totalOrders']),
      paidOrders: _toInt(json['paidOrders']),
      paidOrderValue: _toDouble(json['paidOrderValue']),
      percentage: _toDouble(json['percentage']),
    );
  }

  static int _toInt(dynamic value) {
    if (value is num) return value.toInt();
    return int.tryParse(value?.toString() ?? '') ?? 0;
  }

  static double _toDouble(dynamic value) {
    if (value is num) return value.toDouble();
    return double.tryParse(value?.toString() ?? '') ?? 0;
  }
}

class PaymentSummary {
  final String period;
  final String dataSource;
  final bool settlementVerified;
  final int totalOrders;
  final int paidOrders;
  final int pendingOrders;
  final int failedOrders;
  final int otherPaymentStatusOrders;
  final int cancelledOrders;
  final double totalOrderValue;
  final double totalPaidOrderValue;
  final double totalPendingOrderValue;
  final PaymentPeriodSummary today;
  final PaymentPeriodSummary weekly;
  final PaymentPeriodSummary monthly;
  final PaymentPeriodSummary allTime;
  final List<PaymentMethodSummary> paymentMethods;

  const PaymentSummary({
    required this.period,
    required this.dataSource,
    required this.settlementVerified,
    required this.totalOrders,
    required this.paidOrders,
    required this.pendingOrders,
    required this.failedOrders,
    required this.otherPaymentStatusOrders,
    required this.cancelledOrders,
    required this.totalOrderValue,
    required this.totalPaidOrderValue,
    required this.totalPendingOrderValue,
    required this.today,
    required this.weekly,
    required this.monthly,
    required this.allTime,
    required this.paymentMethods,
  });

  factory PaymentSummary.fromJson(Map<String, dynamic> json) {
    PaymentPeriodSummary parsePeriod(String key) {
      final value = json[key];
      if (value is Map) {
        return PaymentPeriodSummary.fromJson(Map<String, dynamic>.from(value));
      }
      return const PaymentPeriodSummary(
        totalOrders: 0,
        paidOrders: 0,
        paidOrderValue: 0,
      );
    }

    final methods = json['paymentMethods'];

    return PaymentSummary(
      period: json['period']?.toString() ?? 'ALL',
      dataSource: json['dataSource']?.toString() ?? '',
      settlementVerified: json['settlementVerified'] == true,
      totalOrders: _toInt(json['totalOrders']),
      paidOrders: _toInt(json['paidOrders']),
      pendingOrders: _toInt(json['pendingOrders']),
      failedOrders: _toInt(json['failedOrders']),
      otherPaymentStatusOrders: _toInt(json['otherPaymentStatusOrders']),
      cancelledOrders: _toInt(json['cancelledOrders']),
      totalOrderValue: _toDouble(json['totalOrderValue']),
      totalPaidOrderValue: _toDouble(json['totalPaidOrderValue']),
      totalPendingOrderValue: _toDouble(json['totalPendingOrderValue']),
      today: parsePeriod('today'),
      weekly: parsePeriod('weekly'),
      monthly: parsePeriod('monthly'),
      allTime: parsePeriod('allTime'),
      paymentMethods: methods is List
          ? methods
                .whereType<Map>()
                .map(
                  (item) => PaymentMethodSummary.fromJson(
                    Map<String, dynamic>.from(item),
                  ),
                )
                .toList()
          : [],
    );
  }

  static int _toInt(dynamic value) {
    if (value is num) return value.toInt();
    return int.tryParse(value?.toString() ?? '') ?? 0;
  }

  static double _toDouble(dynamic value) {
    if (value is num) return value.toDouble();
    return double.tryParse(value?.toString() ?? '') ?? 0;
  }
}
