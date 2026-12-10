# Automated Expense Splitter & Debt Simplifier

A Java and SQL-based group expense tracking application that calculates net balances across shared expenses and applies a greedy heap algorithm to minimize the total number of settlement transactions.

## Features
- **Atomic Expense Recording:** Uses JDBC transactions and batch inserts to record expenses and individual splits safely.
- **Debt Simplification Engine:** Reduces $O(N^2)$ pairwise debts into minimal transactions using Max-Heap and Min-Heap priority queues.
- **SQL Spending Analytics:** Generates category-wise spending shares using SQL window functions.

## Setup
1. Run `schema.sql` in MySQL to initialize the database and sample data.
2. Add the MySQL Connector/J `.jar` to your classpath.
3. Update `DB_USER` and `DB_PASS` in `ExpenseSplitterApp.java`, then compile and run.
