import 'dart:async';

import 'package:flutter/material.dart';

import '../../models/payment.dart';
import '../../services/payment_api_service.dart';

class PaymentsScreen extends StatefulWidget {
  const PaymentsScreen({super.key});

  @override
  State<PaymentsScreen> createState() => _PaymentsScreenState();
}

class _PaymentsScreenState extends State<PaymentsScreen> {
  static const Color brandGreen = Color(0xFF087A35);

  final PaymentApiService _paymentApi = PaymentApiService();
  final TextEditingController _searchController = TextEditingController();

  List<PaymentRecord> _payments = [];
  PaymentSummary? _summary;

  bool _loading = true;
  bool _loadingPayments = false;

  String? _errorMessage;

  String _selectedPeriod = 'All';
  String _selectedMethod = 'All';
  String _searchQuery = '';

  Timer? _searchDebounce;

  String get _periodApiValue {
    switch (_selectedPeriod) {
      case 'Today':
        return 'TODAY';
      case 'Weekly':
        return 'WEEKLY';
      case 'Monthly':
        return 'MONTHLY';
      default:
        return 'ALL';
    }
  }

  String get _methodApiValue {
    switch (_selectedMethod) {
      case 'UPI':
        return 'UPI';
      case 'Card':
        return 'CARD';
      case 'COD':
        return 'COD';
      default:
        return 'ALL';
    }
  }

  @override
  void initState() {
    super.initState();
    _loadData();
  }

  @override
  void dispose() {
    _searchDebounce?.cancel();
    _searchController.dispose();
    super.dispose();
  }

  Future<void> _loadData({bool showLoading = true}) async {
    if (!mounted) return;

    setState(() {
      if (showLoading) _loading = true;
      _errorMessage = null;
    });

    try {
      final results = await Future.wait([
        _paymentApi.getPayments(
          period: _periodApiValue,
          method: _methodApiValue,
          status: 'ALL',
          search: _searchQuery,
        ),
        _paymentApi.getPaymentSummary(period: _periodApiValue),
      ]);

      if (!mounted) return;

      setState(() {
        _payments = results[0] as List<PaymentRecord>;
        _summary = results[1] as PaymentSummary;
        _loading = false;
        _loadingPayments = false;
      });
    } catch (e) {
      if (!mounted) return;

      setState(() {
        _loading = false;
        _loadingPayments = false;
        _errorMessage = e.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  Future<void> _loadPaymentsOnly() async {
    if (!mounted) return;

    setState(() {
      _loadingPayments = true;
      _errorMessage = null;
    });

    try {
      final payments = await _paymentApi.getPayments(
        period: _periodApiValue,
        method: _methodApiValue,
        status: 'ALL',
        search: _searchQuery,
      );

      if (!mounted) return;

      setState(() {
        _payments = payments;
        _loadingPayments = false;
      });
    } catch (e) {
      if (!mounted) return;

      setState(() {
        _loadingPayments = false;
        _errorMessage = e.toString().replaceFirst('Exception: ', '');
      });
    }
  }

  void _onSearchChanged(String value) {
    _searchQuery = value;

    _searchDebounce?.cancel();
    _searchDebounce = Timer(
      const Duration(milliseconds: 500),
      _loadPaymentsOnly,
    );

    setState(() {});
  }

  PaymentMethodSummary? _getMethodSummary(String method) {
    if (_summary == null) return null;

    for (final item in _summary!.paymentMethods) {
      if (item.method.toUpperCase() == method) {
        return item;
      }
    }

    return null;
  }

  double _methodAmount(String method) {
    return _getMethodSummary(method)?.paidOrderValue ?? 0;
  }

  double _methodPercentage(String method) {
    final total = _summary?.totalPaidOrderValue ?? 0;
    if (total <= 0) return 0;

    return (_methodAmount(method) / total) * 100;
  }

  PaymentPeriodSummary get _selectedPeriodSummary {
    if (_summary == null) {
      return const PaymentPeriodSummary(
        totalOrders: 0,
        paidOrders: 0,
        paidOrderValue: 0,
      );
    }

    switch (_selectedPeriod) {
      case 'Today':
        return _summary!.today;
      case 'Weekly':
        return _summary!.weekly;
      case 'Monthly':
        return _summary!.monthly;
      default:
        return _summary!.allTime;
    }
  }

  String _formatCurrency(double amount) {
    return '\u20B9${amount.toStringAsFixed(2)}';
  }

  String _formatDate(DateTime? date) {
    if (date == null) return 'N/A';

    final localDate = date.toLocal();

    return '${localDate.day.toString().padLeft(2, '0')}/'
        '${localDate.month.toString().padLeft(2, '0')}/'
        '${localDate.year} '
        '${localDate.hour.toString().padLeft(2, '0')}:'
        '${localDate.minute.toString().padLeft(2, '0')}';
  }

  String _displayMethod(String method) {
    switch (method.toUpperCase()) {
      case 'UPI':
        return 'UPI';
      case 'CARD':
        return 'CARD';
      case 'COD':
        return 'COD';
      default:
        return method.isEmpty ? 'OTHER' : method.toUpperCase();
    }
  }

  Color _statusColor(String status) {
    switch (status.toUpperCase()) {
      case 'PAID':
        return brandGreen;
      case 'PENDING':
        return Colors.orange.shade900;
      case 'FAILED':
        return Colors.red.shade700;
      default:
        return Colors.blueGrey.shade700;
    }
  }

  Color _statusBackground(String status) {
    switch (status.toUpperCase()) {
      case 'PAID':
        return const Color(0xFFE4F5E8);
      case 'PENDING':
        return const Color(0xFFFFF3E0);
      case 'FAILED':
        return const Color(0xFFFFEBEE);
      default:
        return const Color(0xFFECEFF1);
    }
  }

  IconData _methodIcon(String method) {
    switch (method.toUpperCase()) {
      case 'UPI':
        return Icons.qr_code_2_rounded;
      case 'CARD':
        return Icons.credit_card_rounded;
      case 'COD':
        return Icons.payments_rounded;
      default:
        return Icons.account_balance_wallet_outlined;
    }
  }

  Color _methodColor(String method) {
    switch (method.toUpperCase()) {
      case 'UPI':
        return const Color(0xFF5F259F);
      case 'CARD':
        return const Color(0xFF1976D2);
      case 'COD':
        return const Color(0xFF2E7D32);
      default:
        return Colors.blueGrey;
    }
  }

  Color _methodBackground(String method) {
    switch (method.toUpperCase()) {
      case 'UPI':
        return const Color(0xFFF3E8FF);
      case 'CARD':
        return const Color(0xFFE3F2FD);
      case 'COD':
        return const Color(0xFFE8F5E9);
      default:
        return const Color(0xFFECEFF1);
    }
  }

  Future<void> _showPaymentDetails(PaymentRecord payment) async {
    showDialog(
      context: context,
      barrierDismissible: false,
      builder: (dialogContext) {
        return const Center(
          child: CircularProgressIndicator(color: brandGreen),
        );
      },
    );

    try {
      final details = await _paymentApi.getPaymentByOrderId(payment.orderId);

      if (!mounted) return;

      Navigator.of(context, rootNavigator: true).pop();

      await showDialog(
        context: context,
        builder: (context) {
          return AlertDialog(
            shape: RoundedRectangleBorder(
              borderRadius: BorderRadius.circular(16),
            ),
            title: const Text(
              'Payment Details',
              style: TextStyle(
                fontWeight: FontWeight.w800,
                color: Color(0xFF172D1E),
              ),
            ),
            content: SizedBox(
              width: 420,
              child: SingleChildScrollView(
                child: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    _detailRow('Order ID', details.orderId),
                    _detailRow(
                      'Transaction ID',
                      details.transactionId.isEmpty
                          ? 'Not available'
                          : details.transactionId,
                    ),
                    _detailRow('Customer', details.customerName),
                    _detailRow(
                      'Payment Method',
                      _displayMethod(details.paymentCategory),
                    ),
                    _detailRow('Payment Status', details.paymentStatus),
                    _detailRow('Order Status', details.orderStatus),
                    _detailRow('Amount', _formatCurrency(details.amount)),
                    _detailRow(
                      'Order Date',
                      _formatDate(details.orderCreatedAt),
                    ),
                    _detailRow('Data Source', details.dataSource),
                    _detailRow(
                      'Settlement Verified',
                      details.settlementVerified ? 'Yes' : 'No',
                    ),
                  ],
                ),
              ),
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(context),
                child: const Text('Close', style: TextStyle(color: brandGreen)),
              ),
            ],
          );
        },
      );
    } catch (e) {
      if (!mounted) return;

      Navigator.of(context, rootNavigator: true).pop();

      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            'Unable to load payment details: '
            '${e.toString().replaceFirst('Exception: ', '')}',
          ),
          backgroundColor: Colors.red.shade700,
        ),
      );
    }
  }

  Widget _detailRow(String label, String value) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 145,
            child: Text(
              label,
              style: TextStyle(
                fontSize: 13,
                color: Colors.grey.shade700,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
          Expanded(
            child: Text(
              value.isEmpty ? 'N/A' : value,
              style: const TextStyle(
                fontSize: 13,
                fontWeight: FontWeight.w700,
                color: Color(0xFF172D1E),
              ),
            ),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) {
      return const Center(child: CircularProgressIndicator(color: brandGreen));
    }

    if (_errorMessage != null && _summary == null) {
      return _buildErrorScreen();
    }

    final summary = _summary;
    if (summary == null) {
      return _buildErrorScreen();
    }

    final today = summary.today;
    final weekly = summary.weekly;
    final monthly = summary.monthly;
    final selectedPeriod = _selectedPeriodSummary;

    return Scaffold(
      backgroundColor: const Color(0xFFF3F7F4),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(28),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _buildHeader(),
            const SizedBox(height: 16),

            if (_errorMessage != null) _buildInlineError(),

            if (!summary.settlementVerified) _buildSettlementNotice(),

            const SizedBox(height: 24),

            LayoutBuilder(
              builder: (context, constraints) {
                final width = constraints.maxWidth > 1050
                    ? (constraints.maxWidth - 32) / 3
                    : constraints.maxWidth > 650
                    ? (constraints.maxWidth - 16) / 2
                    : constraints.maxWidth;

                return Wrap(
                  spacing: 16,
                  runSpacing: 16,
                  children: [
                    _earningsCard(
                      width: width,
                      title: "Today's Paid Order Value",
                      amount: _formatCurrency(today.paidOrderValue),
                      subtitle: '${today.paidOrders} paid orders today',
                      icon: Icons.today_rounded,
                      color: Colors.green.shade800,
                      bgAccent: const Color(0xFFE8F6EB),
                    ),
                    _earningsCard(
                      width: width,
                      title: 'Weekly Paid Order Value',
                      amount: _formatCurrency(weekly.paidOrderValue),
                      subtitle: '${weekly.paidOrders} paid orders this week',
                      icon: Icons.calendar_view_week_rounded,
                      color: Colors.blue.shade800,
                      bgAccent: const Color(0xFFEBF3FC),
                    ),
                    _earningsCard(
                      width: width,
                      title: 'Monthly Paid Order Value',
                      amount: _formatCurrency(monthly.paidOrderValue),
                      subtitle: '${monthly.paidOrders} paid orders this month',
                      icon: Icons.calendar_month_rounded,
                      color: Colors.teal.shade800,
                      bgAccent: const Color(0xFFE6F5F5),
                    ),
                  ],
                );
              },
            ),

            const SizedBox(height: 28),

            const Text(
              'Payment Mode Breakdown',
              style: TextStyle(
                fontSize: 18,
                fontWeight: FontWeight.w800,
                color: Color(0xFF172D1E),
              ),
            ),
            const SizedBox(height: 14),

            LayoutBuilder(
              builder: (context, constraints) {
                final cardWidth = constraints.maxWidth > 950
                    ? (constraints.maxWidth - 32) / 3
                    : constraints.maxWidth;

                return Wrap(
                  spacing: 16,
                  runSpacing: 16,
                  children: [
                    _paymentMethodCard(
                      width: cardWidth,
                      methodName: 'UPI (PhonePe / GPay)',
                      amount: _methodAmount('UPI'),
                      percentage: _methodPercentage('UPI'),
                      icon: Icons.qr_code_2_rounded,
                      color: const Color(0xFF5F259F),
                      bgAccent: const Color(0xFFF3E8FF),
                    ),
                    _paymentMethodCard(
                      width: cardWidth,
                      methodName: 'Credit / Debit Cards',
                      amount: _methodAmount('CARD'),
                      percentage: _methodPercentage('CARD'),
                      icon: Icons.credit_card_rounded,
                      color: const Color(0xFF1976D2),
                      bgAccent: const Color(0xFFE3F2FD),
                    ),
                    _paymentMethodCard(
                      width: cardWidth,
                      methodName: 'Cash on Delivery (COD)',
                      amount: _methodAmount('COD'),
                      percentage: _methodPercentage('COD'),
                      icon: Icons.payments_rounded,
                      color: const Color(0xFF2E7D32),
                      bgAccent: const Color(0xFFE8F5E9),
                    ),
                  ],
                );
              },
            ),

            const SizedBox(height: 32),

            _buildTransactionSection(selectedPeriod),
          ],
        ),
      ),
    );
  }

  Widget _buildHeader() {
    return Row(
      mainAxisAlignment: MainAxisAlignment.spaceBetween,
      children: [
        const Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Earnings & Payments Overview',
                style: TextStyle(
                  fontSize: 26,
                  fontWeight: FontWeight.w800,
                  color: Color(0xFF172D1E),
                ),
              ),
              SizedBox(height: 4),
              Text(
                'Track paid orders, UPI, Card and COD payment records.',
                style: TextStyle(color: Color(0xFF657568), fontSize: 13),
              ),
            ],
          ),
        ),
        const SizedBox(width: 12),
        ElevatedButton.icon(
          onPressed: _loadingPayments ? null : () => _loadData(),
          icon: const Icon(Icons.refresh, size: 18),
          label: const Text('Refresh Payments'),
          style: ElevatedButton.styleFrom(
            backgroundColor: Colors.white,
            foregroundColor: brandGreen,
            elevation: 0,
            side: const BorderSide(color: Color(0xFFD3E0D5)),
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
          ),
        ),
      ],
    );
  }

  Widget _buildSettlementNotice() {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: const Color(0xFFFFF8E1),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: const Color(0xFFFFE0A3)),
      ),
      child: const Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Icon(Icons.info_outline_rounded, color: Color(0xFF956000), size: 21),
          SizedBox(width: 10),
          Expanded(
            child: Text(
              'These figures are based on order records. '
              'Gateway settlements have not been independently verified.',
              style: TextStyle(
                color: Color(0xFF795500),
                fontSize: 12,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildInlineError() {
    return Container(
      width: double.infinity,
      margin: const EdgeInsets.only(bottom: 16),
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: const Color(0xFFFFEBEE),
        borderRadius: BorderRadius.circular(10),
      ),
      child: Text(
        _errorMessage ?? 'Unable to load payments.',
        style: TextStyle(color: Colors.red.shade800, fontSize: 12),
      ),
    );
  }

  Widget _buildErrorScreen() {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(
              Icons.cloud_off_rounded,
              size: 48,
              color: Colors.redAccent,
            ),
            const SizedBox(height: 14),
            const Text(
              'Unable to load payment data',
              style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 8),
            Text(
              _errorMessage ?? 'Please try again.',
              textAlign: TextAlign.center,
              style: TextStyle(color: Colors.grey.shade700),
            ),
            const SizedBox(height: 18),
            ElevatedButton.icon(
              onPressed: () => _loadData(),
              icon: const Icon(Icons.refresh),
              label: const Text('Retry'),
              style: ElevatedButton.styleFrom(
                backgroundColor: brandGreen,
                foregroundColor: Colors.white,
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildTransactionSection(PaymentPeriodSummary selectedPeriod) {
    return Container(
      padding: const EdgeInsets.all(22),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: const Color(0xFFE2EBE3)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Wrap(
            alignment: WrapAlignment.spaceBetween,
            crossAxisAlignment: WrapCrossAlignment.center,
            spacing: 12,
            runSpacing: 10,
            children: [
              const Text(
                'Payment Records',
                style: TextStyle(
                  fontSize: 18,
                  fontWeight: FontWeight.w800,
                  color: Color(0xFF172D1E),
                ),
              ),
              Text(
                'Paid Order Value: ${_formatCurrency(selectedPeriod.paidOrderValue)}',
                style: const TextStyle(
                  fontWeight: FontWeight.bold,
                  color: brandGreen,
                  fontSize: 14,
                ),
              ),
            ],
          ),

          const SizedBox(height: 16),

          Wrap(
            spacing: 16,
            runSpacing: 12,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              SizedBox(
                width: 280,
                child: TextField(
                  controller: _searchController,
                  maxLength: 100,
                  onChanged: _onSearchChanged,
                  decoration: InputDecoration(
                    counterText: '',
                    hintText: 'Search TXN ID or Customer...',
                    prefixIcon: const Icon(Icons.search, size: 20),
                    contentPadding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 10,
                    ),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(10),
                    ),
                    suffixIcon: _searchQuery.isEmpty
                        ? null
                        : IconButton(
                            icon: const Icon(Icons.clear, size: 18),
                            onPressed: () {
                              _searchDebounce?.cancel();
                              _searchController.clear();
                              setState(() => _searchQuery = '');
                              _loadPaymentsOnly();
                            },
                          ),
                  ),
                ),
              ),

              Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const Text(
                    'Period: ',
                    style: TextStyle(fontWeight: FontWeight.bold, fontSize: 13),
                  ),
                  DropdownButton<String>(
                    value: _selectedPeriod,
                    underline: const SizedBox(),
                    items: const [
                      DropdownMenuItem(value: 'All', child: Text('All Time')),
                      DropdownMenuItem(value: 'Today', child: Text('Today')),
                      DropdownMenuItem(
                        value: 'Weekly',
                        child: Text('This Week'),
                      ),
                      DropdownMenuItem(
                        value: 'Monthly',
                        child: Text('This Month'),
                      ),
                    ],
                    onChanged: (value) {
                      if (value == null) return;

                      setState(() => _selectedPeriod = value);
                      _loadData();
                    },
                  ),
                ],
              ),

              Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const Text(
                    'Method: ',
                    style: TextStyle(fontWeight: FontWeight.bold, fontSize: 13),
                  ),
                  DropdownButton<String>(
                    value: _selectedMethod,
                    underline: const SizedBox(),
                    items: const [
                      DropdownMenuItem(
                        value: 'All',
                        child: Text('All Methods'),
                      ),
                      DropdownMenuItem(
                        value: 'UPI',
                        child: Text('UPI (PhonePe/GPay)'),
                      ),
                      DropdownMenuItem(value: 'Card', child: Text('Cards')),
                      DropdownMenuItem(
                        value: 'COD',
                        child: Text('Cash on Delivery'),
                      ),
                    ],
                    onChanged: (value) {
                      if (value == null) return;

                      setState(() => _selectedMethod = value);
                      _loadPaymentsOnly();
                    },
                  ),
                ],
              ),
            ],
          ),

          const SizedBox(height: 16),

          if (_loadingPayments)
            const Padding(
              padding: EdgeInsets.all(20),
              child: Center(
                child: CircularProgressIndicator(color: brandGreen),
              ),
            )
          else if (_payments.isEmpty)
            const Padding(
              padding: EdgeInsets.all(24),
              child: Center(child: Text('No payment records found.')),
            )
          else
            ClipRRect(
              borderRadius: BorderRadius.circular(12),
              child: SingleChildScrollView(
                scrollDirection: Axis.horizontal,
                child: DataTable(
                  headingRowColor: WidgetStateProperty.all(
                    const Color(0xFFF4F8F5),
                  ),
                  columnSpacing: 28,
                  columns: const [
                    DataColumn(
                      label: Text(
                        'Transaction ID',
                        style: TextStyle(fontWeight: FontWeight.bold),
                      ),
                    ),
                    DataColumn(
                      label: Text(
                        'Order ID',
                        style: TextStyle(fontWeight: FontWeight.bold),
                      ),
                    ),
                    DataColumn(
                      label: Text(
                        'Customer',
                        style: TextStyle(fontWeight: FontWeight.bold),
                      ),
                    ),
                    DataColumn(
                      label: Text(
                        'Method',
                        style: TextStyle(fontWeight: FontWeight.bold),
                      ),
                    ),
                    DataColumn(
                      label: Text(
                        'Amount',
                        style: TextStyle(fontWeight: FontWeight.bold),
                      ),
                    ),
                    DataColumn(
                      label: Text(
                        'Payment Status',
                        style: TextStyle(fontWeight: FontWeight.bold),
                      ),
                    ),
                    DataColumn(
                      label: Text(
                        'Date & Time',
                        style: TextStyle(fontWeight: FontWeight.bold),
                      ),
                    ),
                  ],
                  rows: _payments.map((payment) {
                    final method = payment.paymentCategory;
                    final methodColor = _methodColor(method);
                    final methodBg = _methodBackground(method);
                    final status = payment.paymentStatus;

                    return DataRow(
                      cells: [
                        DataCell(
                          Text(
                            payment.transactionId.isNotEmpty
                                ? payment.transactionId
                                : 'N/A',
                            style: const TextStyle(
                              fontWeight: FontWeight.bold,
                              fontSize: 12,
                            ),
                          ),
                          onTap: () => _showPaymentDetails(payment),
                        ),
                        DataCell(
                          Text(payment.orderId),
                          onTap: () => _showPaymentDetails(payment),
                        ),
                        DataCell(
                          Text(payment.customerName),
                          onTap: () => _showPaymentDetails(payment),
                        ),
                        DataCell(
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 10,
                              vertical: 4,
                            ),
                            decoration: BoxDecoration(
                              color: methodBg,
                              borderRadius: BorderRadius.circular(10),
                            ),
                            child: Row(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                Icon(
                                  _methodIcon(method),
                                  color: methodColor,
                                  size: 14,
                                ),
                                const SizedBox(width: 6),
                                Text(
                                  _displayMethod(method),
                                  style: TextStyle(
                                    color: methodColor,
                                    fontWeight: FontWeight.bold,
                                    fontSize: 11,
                                  ),
                                ),
                              ],
                            ),
                          ),
                          onTap: () => _showPaymentDetails(payment),
                        ),
                        DataCell(
                          Text(
                            _formatCurrency(payment.amount),
                            style: const TextStyle(
                              fontWeight: FontWeight.bold,
                              color: brandGreen,
                            ),
                          ),
                          onTap: () => _showPaymentDetails(payment),
                        ),
                        DataCell(
                          Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 10,
                              vertical: 4,
                            ),
                            decoration: BoxDecoration(
                              color: _statusBackground(status),
                              borderRadius: BorderRadius.circular(10),
                            ),
                            child: Text(
                              status.isEmpty ? 'OTHER' : status.toUpperCase(),
                              style: TextStyle(
                                color: _statusColor(status),
                                fontWeight: FontWeight.bold,
                                fontSize: 11,
                              ),
                            ),
                          ),
                          onTap: () => _showPaymentDetails(payment),
                        ),
                        DataCell(
                          Text(
                            _formatDate(payment.orderCreatedAt),
                            style: const TextStyle(fontSize: 12),
                          ),
                          onTap: () => _showPaymentDetails(payment),
                        ),
                      ],
                    );
                  }).toList(),
                ),
              ),
            ),

          const SizedBox(height: 10),
          Text(
            '${_payments.length} payment records loaded. '
            'Select a row to view payment details.',
            style: TextStyle(fontSize: 11, color: Colors.grey.shade600),
          ),
        ],
      ),
    );
  }

  Widget _earningsCard({
    required double width,
    required String title,
    required String amount,
    required String subtitle,
    required IconData icon,
    required Color color,
    required Color bgAccent,
  }) {
    return Container(
      width: width,
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: const Color(0xFFE2EBE3)),
        boxShadow: const [
          BoxShadow(color: Colors.black12, blurRadius: 8, offset: Offset(0, 2)),
        ],
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Expanded(
                child: Text(
                  title,
                  style: TextStyle(
                    fontSize: 13,
                    fontWeight: FontWeight.w600,
                    color: Colors.grey.shade600,
                  ),
                ),
              ),
              Container(
                padding: const EdgeInsets.all(10),
                decoration: BoxDecoration(
                  color: bgAccent,
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Icon(icon, color: color, size: 22),
              ),
            ],
          ),
          const SizedBox(height: 12),
          Text(
            amount,
            style: const TextStyle(
              fontSize: 26,
              fontWeight: FontWeight.w800,
              color: Color(0xFF172D1E),
            ),
          ),
          const SizedBox(height: 8),
          Text(
            subtitle,
            style: TextStyle(
              fontSize: 12,
              color: color,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }

  Widget _paymentMethodCard({
    required double width,
    required String methodName,
    required double amount,
    required double percentage,
    required IconData icon,
    required Color color,
    required Color bgAccent,
  }) {
    final progress = (percentage / 100).clamp(0.0, 1.0);

    return Container(
      width: width,
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        color: Colors.white,
        borderRadius: BorderRadius.circular(16),
        border: Border.all(color: const Color(0xFFE2EBE3)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                padding: const EdgeInsets.all(10),
                decoration: BoxDecoration(
                  color: bgAccent,
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Icon(icon, color: color, size: 22),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      methodName,
                      style: const TextStyle(
                        fontWeight: FontWeight.bold,
                        fontSize: 14,
                      ),
                    ),
                    Text(
                      '${percentage.toStringAsFixed(1)}% of paid order value',
                      style: TextStyle(
                        fontSize: 11,
                        color: Colors.grey.shade600,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: 16),
          Text(
            _formatCurrency(amount),
            style: TextStyle(
              fontSize: 22,
              fontWeight: FontWeight.w800,
              color: color,
            ),
          ),
          const SizedBox(height: 10),
          ClipRRect(
            borderRadius: BorderRadius.circular(6),
            child: LinearProgressIndicator(
              value: progress,
              minHeight: 8,
              backgroundColor: bgAccent,
              valueColor: AlwaysStoppedAnimation<Color>(color),
            ),
          ),
        ],
      ),
    );
  }
}
