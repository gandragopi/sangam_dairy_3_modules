import 'package:flutter/material.dart';

import '../../models/customer.dart';
import '../../models/order.dart';
import '../../services/customer_api_service.dart';

class CustomersScreen extends StatefulWidget {
  const CustomersScreen({super.key});

  @override
  State<CustomersScreen> createState() => _CustomersScreenState();
}

class _CustomerHistory {
  final Customer customer;
  final List<Order> orders;

  const _CustomerHistory({required this.customer, required this.orders});
}

class _CustomersScreenState extends State<CustomersScreen> {
  static const Color brandGreen = Color(0xFF087A35);

  final CustomerApiService _customerApi = CustomerApiService();

  List<Customer> _customers = [];
  bool _loading = true;
  String? _errorMessage;

  @override
  void initState() {
    super.initState();
    _loadCustomers();
  }

  Future<void> _loadCustomers() async {
    setState(() {
      _loading = true;
      _errorMessage = null;
    });

    try {
      final customers = await _customerApi.getCustomers();

      if (!mounted) return;

      setState(() {
        _customers = customers;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;

      setState(() {
        _loading = false;
        _errorMessage = e.toString().replaceFirst('Exception: ', '');
      });

      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(_errorMessage!),
          backgroundColor: Colors.red.shade700,
        ),
      );
    }
  }

  Future<_CustomerHistory> _loadCustomerHistory(String customerId) async {
    final customer = await _customerApi.getCustomerById(customerId);
    final orders = await _customerApi.getCustomerOrders(customerId);

    return _CustomerHistory(customer: customer, orders: orders);
  }

  void _showCustomerPurchaseHistory(Customer customer) {
    final historyFuture = _loadCustomerHistory(customer.id);

    showDialog(
      context: context,
      builder: (dialogContext) {
        return AlertDialog(
          title: Row(
            children: [
              CircleAvatar(
                backgroundColor: brandGreen.withValues(alpha: 0.15),
                child: Text(
                  customer.name.isNotEmpty
                      ? customer.name[0].toUpperCase()
                      : 'C',
                  style: const TextStyle(
                    color: brandGreen,
                    fontWeight: FontWeight.bold,
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      customer.name,
                      style: const TextStyle(
                        fontSize: 18,
                        fontWeight: FontWeight.bold,
                      ),
                    ),
                    Text(
                      '${customer.phone} • ${customer.city}',
                      style: const TextStyle(fontSize: 12, color: Colors.grey),
                    ),
                  ],
                ),
              ),
            ],
          ),
          content: SizedBox(
            width: 580,
            height: 430,
            child: FutureBuilder<_CustomerHistory>(
              future: historyFuture,
              builder: (context, snapshot) {
                if (snapshot.connectionState == ConnectionState.waiting) {
                  return const Center(
                    child: CircularProgressIndicator(color: brandGreen),
                  );
                }

                if (snapshot.hasError) {
                  return _buildDialogError(snapshot.error.toString());
                }

                if (!snapshot.hasData) {
                  return const Center(
                    child: Text('No customer information available.'),
                  );
                }

                final history = snapshot.data!;

                return Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    _buildCustomerDetails(history.customer),
                    const SizedBox(height: 18),
                    const Text(
                      'Customer Purchase History & Orders',
                      style: TextStyle(
                        fontWeight: FontWeight.bold,
                        fontSize: 15,
                      ),
                    ),
                    const SizedBox(height: 12),
                    Expanded(
                      child: history.orders.isEmpty
                          ? const Center(
                              child: Text(
                                'No orders found for this customer.',
                                style: TextStyle(color: Colors.grey),
                              ),
                            )
                          : ListView.builder(
                              itemCount: history.orders.length,
                              itemBuilder: (context, index) {
                                return _buildOrderCard(history.orders[index]);
                              },
                            ),
                    ),
                  ],
                );
              },
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.pop(dialogContext),
              child: const Text('Close'),
            ),
          ],
        );
      },
    );
  }

  Widget _buildDialogError(String error) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Icon(Icons.error_outline, color: Colors.red, size: 38),
            const SizedBox(height: 12),
            const Text(
              'Unable to load customer history',
              style: TextStyle(fontWeight: FontWeight.bold),
            ),
            const SizedBox(height: 8),
            Text(
              error.replaceFirst('Exception: ', ''),
              textAlign: TextAlign.center,
              style: const TextStyle(color: Colors.grey, fontSize: 12),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildCustomerDetails(Customer customer) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: const Color(0xFFF4F8F5),
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: const Color(0xFFE2EBE3)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          _detailRow('Customer ID', customer.id),
          _detailRow('Email', customer.email),
          _detailRow('Phone', customer.phone),
          _detailRow('City', customer.city),
          _detailRow('Joined Date', _formatDate(customer.joinedDate)),
          _detailRow('Account Status', customer.active ? 'Active' : 'Inactive'),
          _detailRow('Total Orders', '${customer.totalOrders}'),
          _detailRow(
            'Total Spent',
            '₹${customer.totalSpent.toStringAsFixed(2)}',
          ),
        ],
      ),
    );
  }

  Widget _detailRow(String label, String value) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 3),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          SizedBox(
            width: 115,
            child: Text(
              label,
              style: TextStyle(color: Colors.grey.shade700, fontSize: 12),
            ),
          ),
          const Text(': '),
          Expanded(
            child: Text(
              value.isEmpty ? 'Not available' : value,
              style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600),
            ),
          ),
        ],
      ),
    );
  }

  Widget _buildOrderCard(Order order) {
    final statusColor = _statusColor(order.status);

    return Container(
      margin: const EdgeInsets.only(bottom: 10),
      padding: const EdgeInsets.all(12),
      decoration: BoxDecoration(
        color: const Color(0xFFF9FBF9),
        borderRadius: BorderRadius.circular(10),
        border: Border.all(color: const Color(0xFFE2EBE3)),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [
              Expanded(
                child: Text(
                  order.id,
                  style: const TextStyle(
                    fontWeight: FontWeight.bold,
                    fontSize: 13,
                  ),
                ),
              ),
              Text(
                '₹${order.totalAmount.toStringAsFixed(2)}',
                style: const TextStyle(
                  fontWeight: FontWeight.bold,
                  color: brandGreen,
                  fontSize: 14,
                ),
              ),
            ],
          ),
          const SizedBox(height: 7),
          Text(
            'Date: ${_formatDateTime(order.createdAt)}',
            style: TextStyle(color: Colors.grey.shade700, fontSize: 12),
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 6,
            children: [
              _statusChip(order.status, statusColor),
              _statusChip(
                'Payment: ${order.paymentStatus}',
                _statusColor(order.paymentStatus),
              ),
            ],
          ),
          const SizedBox(height: 8),
          Text(
            'Payment Method: ${_displayValue(order.paymentMethod)}',
            style: TextStyle(color: Colors.grey.shade700, fontSize: 12),
          ),
          if (order.transactionId.isNotEmpty) ...[
            const SizedBox(height: 4),
            Text(
              'Transaction ID: ${order.transactionId}',
              style: TextStyle(color: Colors.grey.shade700, fontSize: 12),
            ),
          ],
          const SizedBox(height: 6),
          Text(
            order.items.isEmpty
                ? 'Item details are not provided by this API.'
                : '${order.items.length} order item(s)',
            style: TextStyle(
              color: Colors.grey.shade600,
              fontSize: 11,
              fontStyle: FontStyle.italic,
            ),
          ),
        ],
      ),
    );
  }

  Widget _statusChip(String label, Color color) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.10),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Text(
        label,
        style: TextStyle(
          color: color,
          fontSize: 10,
          fontWeight: FontWeight.bold,
        ),
      ),
    );
  }

  Color _statusColor(String status) {
    switch (status.toUpperCase()) {
      case 'DELIVERED':
      case 'PAID':
      case 'SUCCESS':
        return Colors.green.shade700;
      case 'PENDING':
      case 'PROCESSING':
        return Colors.orange.shade800;
      case 'CANCELLED':
      case 'FAILED':
        return Colors.red.shade700;
      default:
        return Colors.blueGrey;
    }
  }

  String _displayValue(String value) {
    if (value.isEmpty) return 'Not available';
    return value;
  }

  String _formatDate(DateTime date) {
    return '${date.day.toString().padLeft(2, '0')}/'
        '${date.month.toString().padLeft(2, '0')}/'
        '${date.year}';
  }

  String _formatDateTime(DateTime date) {
    final hour = date.hour % 12 == 0 ? 12 : date.hour % 12;
    final minute = date.minute.toString().padLeft(2, '0');
    final period = date.hour >= 12 ? 'PM' : 'AM';

    return '${_formatDate(date)}  $hour:$minute $period';
  }

  Widget _buildCustomerTable() {
    if (_customers.isEmpty) {
      return const Center(
        child: Text(
          'No customers found.',
          style: TextStyle(color: Colors.grey, fontSize: 14),
        ),
      );
    }

    return SingleChildScrollView(
      scrollDirection: Axis.vertical,
      child: SingleChildScrollView(
        scrollDirection: Axis.horizontal,
        child: DataTable(
          headingRowColor: WidgetStateProperty.all(const Color(0xFFF4F8F5)),
          columnSpacing: 28,
          columns: const [
            DataColumn(
              label: Text(
                'Customer ID',
                style: TextStyle(fontWeight: FontWeight.bold),
              ),
            ),
            DataColumn(
              label: Text(
                'Name',
                style: TextStyle(fontWeight: FontWeight.bold),
              ),
            ),
            DataColumn(
              label: Text(
                'Phone',
                style: TextStyle(fontWeight: FontWeight.bold),
              ),
            ),
            DataColumn(
              label: Text(
                'City',
                style: TextStyle(fontWeight: FontWeight.bold),
              ),
            ),
            DataColumn(
              label: Text(
                'Total Orders',
                style: TextStyle(fontWeight: FontWeight.bold),
              ),
            ),
            DataColumn(
              label: Text(
                'Total Spent',
                style: TextStyle(fontWeight: FontWeight.bold),
              ),
            ),
            DataColumn(
              label: Text(
                'Actions',
                style: TextStyle(fontWeight: FontWeight.bold),
              ),
            ),
          ],
          rows: _customers.map((customer) {
            return DataRow(
              cells: [
                DataCell(
                  Text(
                    customer.id,
                    style: const TextStyle(fontWeight: FontWeight.bold),
                  ),
                ),
                DataCell(
                  Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      CircleAvatar(
                        radius: 14,
                        backgroundColor: brandGreen.withValues(alpha: 0.15),
                        child: Text(
                          customer.name.isNotEmpty
                              ? customer.name[0].toUpperCase()
                              : 'C',
                          style: const TextStyle(
                            color: brandGreen,
                            fontWeight: FontWeight.bold,
                            fontSize: 12,
                          ),
                        ),
                      ),
                      const SizedBox(width: 10),
                      Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          Text(
                            customer.name,
                            style: const TextStyle(fontWeight: FontWeight.bold),
                          ),
                          Text(
                            customer.email,
                            style: const TextStyle(
                              fontSize: 11,
                              color: Colors.grey,
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
                DataCell(Text(customer.phone)),
                DataCell(Text(customer.city)),
                DataCell(Text('${customer.totalOrders}')),
                DataCell(
                  Text(
                    '₹${customer.totalSpent.toStringAsFixed(0)}',
                    style: const TextStyle(
                      fontWeight: FontWeight.bold,
                      color: brandGreen,
                    ),
                  ),
                ),
                DataCell(
                  ElevatedButton.icon(
                    onPressed: () => _showCustomerPurchaseHistory(customer),
                    style: ElevatedButton.styleFrom(
                      backgroundColor: brandGreen.withValues(alpha: 0.1),
                      foregroundColor: brandGreen,
                      elevation: 0,
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 6,
                      ),
                    ),
                    icon: const Icon(Icons.receipt_long_outlined, size: 14),
                    label: const Text(
                      'Purchase History',
                      style: TextStyle(
                        fontSize: 11,
                        fontWeight: FontWeight.bold,
                      ),
                    ),
                  ),
                ),
              ],
            );
          }).toList(),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFFF3F7F4),
      body: Padding(
        padding: const EdgeInsets.all(28),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Text(
                      'Registered Customers Directory',
                      style: TextStyle(
                        fontSize: 26,
                        fontWeight: FontWeight.w800,
                        color: Color(0xFF172D1E),
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      'Manage customer accounts, purchase history, and contact profiles.',
                      style: TextStyle(
                        color: Colors.grey.shade700,
                        fontSize: 13,
                      ),
                    ),
                  ],
                ),
                ElevatedButton.icon(
                  onPressed: _loading ? null : _loadCustomers,
                  icon: const Icon(Icons.refresh, size: 18),
                  label: const Text('Refresh Customers'),
                  style: ElevatedButton.styleFrom(
                    backgroundColor: Colors.white,
                    foregroundColor: brandGreen,
                    elevation: 0,
                    side: const BorderSide(color: Color(0xFFD3E0D5)),
                    padding: const EdgeInsets.symmetric(
                      horizontal: 16,
                      vertical: 12,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 24),
            Expanded(
              child: Container(
                width: double.infinity,
                decoration: BoxDecoration(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(16),
                  border: Border.all(color: const Color(0xFFE2EBE3)),
                ),
                child: ClipRRect(
                  borderRadius: BorderRadius.circular(16),
                  child: _loading
                      ? const Center(
                          child: CircularProgressIndicator(color: brandGreen),
                        )
                      : _errorMessage != null && _customers.isEmpty
                      ? Center(
                          child: Padding(
                            padding: const EdgeInsets.all(24),
                            child: Column(
                              mainAxisSize: MainAxisSize.min,
                              children: [
                                const Icon(
                                  Icons.cloud_off_outlined,
                                  color: Colors.red,
                                  size: 42,
                                ),
                                const SizedBox(height: 12),
                                const Text(
                                  'Unable to load customers',
                                  style: TextStyle(fontWeight: FontWeight.bold),
                                ),
                                const SizedBox(height: 8),
                                Text(
                                  _errorMessage!,
                                  textAlign: TextAlign.center,
                                  style: const TextStyle(
                                    color: Colors.grey,
                                    fontSize: 12,
                                  ),
                                ),
                                const SizedBox(height: 16),
                                ElevatedButton.icon(
                                  onPressed: _loadCustomers,
                                  icon: const Icon(Icons.refresh),
                                  label: const Text('Retry'),
                                ),
                              ],
                            ),
                          ),
                        )
                      : _buildCustomerTable(),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
