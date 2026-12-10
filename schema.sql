CREATE DATABASE IF NOT EXISTS expense_splitter_db;
USE expense_splitter_db;

-- 1. Users Table
CREATE TABLE Users (
    user_id INT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(100) UNIQUE NOT NULL
);

-- 2. Expense Groups Table
CREATE TABLE Expense_Groups (
    group_id INT PRIMARY KEY AUTO_INCREMENT,
    group_name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 3. Expenses Table
CREATE TABLE Expenses (
    expense_id INT PRIMARY KEY AUTO_INCREMENT,
    group_id INT NOT NULL,
    paid_by INT NOT NULL,
    description VARCHAR(255) NOT NULL,
    category VARCHAR(50) NOT NULL,
    total_amount DECIMAL(10, 2) NOT NULL CHECK (total_amount > 0),
    expense_date DATE NOT NULL,
    FOREIGN KEY (group_id) REFERENCES Expense_Groups(group_id) ON DELETE CASCADE,
    FOREIGN KEY (paid_by) REFERENCES Users(user_id)
);

-- 4. Splits Table (Tracks individual shares per expense)
CREATE TABLE Expense_Splits (
    split_id INT PRIMARY KEY AUTO_INCREMENT,
    expense_id INT NOT NULL,
    user_id INT NOT NULL,
    owed_amount DECIMAL(10, 2) NOT NULL CHECK (owed_amount >= 0),
    FOREIGN KEY (expense_id) REFERENCES Expenses(expense_id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES Users(user_id)
);

-- Sample Data
INSERT INTO Users (name, email) VALUES 
('Arjun', 'arjun@example.com'),
('Priya', 'priya@example.com'),
('Karthik', 'karthik@example.com'),
('Meera', 'meera@example.com');

INSERT INTO Expense_Groups (group_name) VALUES ('Goa Weekend Trip');

INSERT INTO Expenses (group_id, paid_by, description, category, total_amount, expense_date) VALUES
(1, 1, 'Villa Booking', 'Accommodation', 12000.00, '2026-11-10'),
(1, 2, 'Seafood Dinner', 'Food', 3200.00, '2026-11-11'),
(1, 3, 'Scooter Rentals', 'Transport', 2400.00, '2026-11-12');

INSERT INTO Expense_Splits (expense_id, user_id, owed_amount) VALUES
(1, 1, 3000.00), (1, 2, 3000.00), (1, 3, 3000.00), (1, 4, 3000.00),
(2, 1, 800.00),  (2, 2, 800.00),  (2, 3, 800.00),  (2, 4, 800.00),
(3, 1, 600.00),  (3, 2, 600.00),  (3, 3, 600.00),  (3, 4, 600.00);

-- Analytical Query 1: Calculate Net Balance per User (Paid - Owed)
SELECT 
    u.user_id,
    u.name,
    COALESCE(p.total_paid, 0) - COALESCE(s.total_owed, 0) AS net_balance
FROM Users u
LEFT JOIN (
    SELECT paid_by, SUM(total_amount) AS total_paid 
    FROM Expenses WHERE group_id = 1 GROUP BY paid_by
) p ON u.user_id = p.paid_by
LEFT JOIN (
    SELECT es.user_id, SUM(es.owed_amount) AS total_owed
    FROM Expense_Splits es
    JOIN Expenses e ON es.expense_id = e.expense_id
    WHERE e.group_id = 1 GROUP BY es.user_id
) s ON u.user_id = s.user_id;

-- Analytical Query 2: Category Spending Breakdown with Running Total (Window Function)
SELECT 
    category,
    SUM(total_amount) AS category_spend,
    ROUND(SUM(total_amount) * 100.0 / SUM(SUM(total_amount)) OVER (), 2) AS percentage_share
FROM Expenses
WHERE group_id = 1
GROUP BY category
ORDER BY category_spend DESC;
