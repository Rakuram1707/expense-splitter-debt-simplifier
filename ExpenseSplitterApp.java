import java.sql.*;
import java.util.*;

public class ExpenseSplitterApp {

    private static final String DB_URL = "jdbc:mysql://localhost:3306/expense_splitter_db";
    private static final String DB_USER = "root";
    private static final String DB_PASS = "your_password";

    static class BalanceNode {
        String userName;
        double amount;

        BalanceNode(String userName, double amount) {
            this.userName = userName;
            this.amount = amount;
        }
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS)) {
            while (true) {
                System.out.println("\n=== Automated Expense Splitter & Debt Simplifier ===");
                System.out.println("1. Add Equal Split Expense");
                System.out.println("2. View Simplified Settlements (Minimum Transactions)");
                System.out.println("3. View Category Spending Analytics");
                System.out.println("4. Exit");
                System.out.print("Choose option: ");
                int choice = scanner.nextInt();

                switch (choice) {
                    case 1 -> addEqualExpense(conn, scanner);
                    case 2 -> simplifyDebts(conn, 1);
                    case 3 -> showCategoryAnalytics(conn, 1);
                    case 4 -> {
                        System.out.println("Exiting...");
                        return;
                    }
                    default -> System.out.println("Invalid choice.");
                }
            }
        } catch (SQLException e) {
            System.err.println("Database Error: " + e.getMessage());
        }
    }

    // Inserts expense and splits atomically using SQL Transactions
    private static void addEqualExpense(Connection conn, Scanner scanner) throws SQLException {
        scanner.nextLine();
        System.out.print("Description: ");
        String desc = scanner.nextLine();
        System.out.print("Category (Food/Transport/Accommodation/Other): ");
        String category = scanner.nextLine();
        System.out.print("Paid by User ID (1-4): ");
        int paidBy = scanner.nextInt();
        System.out.print("Total Amount: ");
        double total = scanner.nextDouble();

        if (total <= 0) {
            System.out.println("Amount must be greater than zero.");
            return;
        }

        conn.setAutoCommit(false);
        try {
            String expSql = "INSERT INTO Expenses (group_id, paid_by, description, category, total_amount, expense_date) VALUES (1, ?, ?, ?, ?, CURDATE())";
            int expenseId;
            try (PreparedStatement ps = conn.prepareStatement(expSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, paidBy);
                ps.setString(2, desc);
                ps.setString(3, category);
                ps.setDouble(4, total);
                ps.executeUpdate();
                ResultSet rs = ps.getGeneratedKeys();
                rs.next();
                expenseId = rs.getInt(1);
            }

            List<Integer> userIds = Arrays.asList(1, 2, 3, 4);
            double splitShare = Math.round((total / userIds.size()) * 100.0) / 100.0;

            String splitSql = "INSERT INTO Expense_Splits (expense_id, user_id, owed_amount) VALUES (?, ?, ?)";
            try (PreparedStatement psSplit = conn.prepareStatement(splitSql)) {
                for (int uid : userIds) {
                    psSplit.setInt(1, expenseId);
                    psSplit.setInt(2, uid);
                    psSplit.setDouble(3, splitShare);
                    psSplit.addBatch();
                }
                psSplit.executeBatch();
            }
            conn.commit();
            System.out.println("Expense recorded and split successfully!");
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(true);
        }
    }

    // Greedy Graph Algorithm using Min/Max Heaps to minimize transactions
    private static void simplifyDebts(Connection conn, int groupId) throws SQLException {
        String query = """
            SELECT u.name, COALESCE(p.total_paid, 0) - COALESCE(s.total_owed, 0) AS net_balance
            FROM Users u
            LEFT JOIN (SELECT paid_by, SUM(total_amount) AS total_paid FROM Expenses WHERE group_id = ? GROUP BY paid_by) p ON u.user_id = p.paid_by
            LEFT JOIN (SELECT es.user_id, SUM(es.owed_amount) AS total_owed FROM Expense_Splits es JOIN Expenses e ON es.expense_id = e.expense_id WHERE e.group_id = ? GROUP BY es.user_id) s ON u.user_id = s.user_id
        """;

        PriorityQueue<BalanceNode> creditors = new PriorityQueue<>((a, b) -> Double.compare(b.amount, a.amount));
        PriorityQueue<BalanceNode> debtors = new PriorityQueue<>(Comparator.comparingDouble(a -> a.amount));

        try (PreparedStatement ps = conn.prepareStatement(query)) {
            ps.setInt(1, groupId);
            ps.setInt(2, groupId);
            ResultSet rs = ps.executeQuery();

            while (rs.next()) {
                String name = rs.getString("name");
                double net = Math.round(rs.getDouble("net_balance") * 100.0) / 100.0;
                if (net > 0.01) {
                    creditors.offer(new BalanceNode(name, net));
                } else if (net < -0.01) {
                    debtors.offer(new BalanceNode(name, net));
                }
            }
        }

        System.out.println("\n--- Simplified Settlement Plan ---");
        if (creditors.isEmpty() && debtors.isEmpty()) {
            System.out.println("All balances are settled!");
            return;
        }

        while (!creditors.isEmpty() && !debtors.isEmpty()) {
            BalanceNode creditor = creditors.poll();
            BalanceNode debtor = debtors.poll();

            double settledAmount = Math.min(creditor.amount, Math.abs(debtor.amount));
            settledAmount = Math.round(settledAmount * 100.0) / 100.0;

            System.out.printf("%s pays %s: INR %.2f%n", debtor.userName, creditor.userName, settledAmount);

            double remCredit = creditor.amount - settledAmount;
            double remDebt = debtor.amount + settledAmount;

            if (remCredit > 0.01) creditors.offer(new BalanceNode(creditor.userName, remCredit));
            if (remDebt < -0.01) debtors.offer(new BalanceNode(debtor.userName, remDebt));
        }
    }

    private static void showCategoryAnalytics(Connection conn, int groupId) throws SQLException {
        String sql = """
            SELECT category, SUM(total_amount) AS spend,
                   ROUND(SUM(total_amount) * 100.0 / SUM(SUM(total_amount)) OVER (), 2) AS pct
            FROM Expenses WHERE group_id = ? GROUP BY category ORDER BY spend DESC
        """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, groupId);
            ResultSet rs = ps.executeQuery();
            System.out.println("\n--- Spending Breakdown ---");
            while (rs.next()) {
                System.out.printf("%-15s | INR %-10.2f | %5.2f%%%n",
                        rs.getString("category"), rs.getDouble("spend"), rs.getDouble("pct"));
            }
        }
    }
}
