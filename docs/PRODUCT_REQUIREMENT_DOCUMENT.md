# Product Requirements Document (PRD)

## 1. Product Overview

Habung (Halo Bung, Ayo Nabung) is an AI-powered personal finance management application designed to help users manage their financial activities, track transactions, monitor multiple financial accounts, and make better financial decisions.

The application combines manual transaction recording, automatic transaction collection through supported notification and email sources, and historical transaction imports. AI is used to categorize transactions, analyze financial patterns, and provide personalized financial insights and recommendations.

Habung aims to provide users with a centralized overview of their financial condition without requiring them to manually manage every aspect of their finances.

## 2. Problem Definition

Users often struggle to:
- Track daily income and expenses consistently.
- Manage money across multiple bank accounts, e-wallets, and cash.
- Categorize transactions manually.
- Monitor their financial condition in one place.
- Understand spending patterns and manage budgets.
- Maintain financial records when transaction information comes from different platforms.
- Gain useful insights from their historical financial data.

## 3. Target Users

The application targets:
- Students and university students.
- Young professionals.
- Individuals living away from their families.
- People who currently manage finances using spreadsheets or manual records.

All target segments are considered equally relevant during the initial MVP development.

## 4. Product Goals and Success Metrics

### Product Goals
- Simplify personal financial management.
- Provide centralized visibility into multiple financial accounts.
- Reduce manual transaction recording and categorization.
- Automate transaction collection where technically supported.
- Help users understand their spending patterns and financial habits.
- Provide personalized financial insights using AI.
- Maintain accurate account balances based on recorded operational transactions.

### Success Metrics
- Users can successfully complete onboarding.
- Users can create and manage multiple financial accounts.
- Users can establish their initial account balances.
- Users can record transactions manually.
- Supported notifications and emails can be processed into transaction records.
- Users can import historical transaction data for financial analysis.
- Transactions are categorized correctly or can be corrected by users.
- Users can view their financial overview and account balances.
- Users receive relevant financial insights and recommendations.

## 5. Product Scope

### 5.1 MVP Features

**A. Personalized Onboarding**
- Collect basic user information.
- Understand financial goals and preferences.
- Configure initial financial settings.
- Guide users through initial account setup.
- Allow users to establish their current account balances.

**B. Multiple Financial Accounts**
- Create and manage multiple accounts.
- Support bank accounts, e-wallets, cash, and other account types.
- Allow users to input their current balance during initial setup.
- Display individual account balances.
- Calculate total balance across all accounts.
- Allow users to update account information and balances when necessary.

**C. Transaction Management**
- Manually record income and expenses.
- Associate each transaction with a financial account.
- Edit and delete transactions.
- Support internal transfers between user-owned accounts.
- Display transaction history.
- Allow users to review and correct transaction information.

**D. Automatic Transaction Collection**
- Automatically detect and collect transaction information from supported bank and e-wallet notifications.
- Automatically extract transaction information from supported emails.
- Process collected information into transaction records.
- Identify relevant transaction details, such as amount, date, description, and account.
- Allow users to review and correct automatically collected transactions.
- Detect potential duplicate transactions to prevent duplicate records.
- Request necessary permissions before accessing notification or email data.
- Support manual transaction recording when automatic collection is unavailable.

Automatic collection through notifications and emails is a core MVP objective. However, actual platform coverage depends on technical feasibility, Android permissions, and the availability and format of transaction information from each provider.

**E. Historical Transaction Import**
- Allow users to import historical transaction records from supported file formats.
- Support transaction exports from compatible banks and e-wallets, such as CSV or other structured formats where available.
- Allow users to select the account associated with the imported data.
- Process imported transactions for categorization and financial analysis.
- Use historical data to understand spending patterns and personalize AI recommendations.
- Clearly distinguish historical transactions from operational transactions.

Historical transactions imported during initial setup are used exclusively for financial analysis and AI personalization. They must not affect account balances, income totals, or expense totals used in operational financial reporting.

Display a clear notice before import explaining that historical transactions are used for analysis and will not change the current account balance.

**F. AI-Based Transaction Categorization**
- Automatically categorize transactions when confidence is sufficiently high.
- Ask users to confirm or correct categories when confidence is low.
- Allow users to change transaction categories manually.
- Apply categorization to both operational and historical transactions.
- Use transaction descriptions and available historical patterns to improve categorization.

**G. Budget Management**
- Create budgets based on spending categories.
- Monitor budget utilization.
- Display remaining budget.
- Provide alerts when spending approaches or exceeds budget limits.

**H. Financial Dashboard**

Display:
- Total balance across all accounts.
- Total income.
- Total expenses.
- Individual account balances.
- Expense breakdown by category.
- Monthly budget progress.
- Financial activity summaries.
- AI-generated financial insights and recommendations.

Historical transactions must be excluded from operational balance and income/expense calculations.

**I. AI Financial Assistance**

AI primarily works in the background to process financial data and generate useful information for users.

Core capabilities:
- Analyze income and expense patterns.
- Identify spending habits and trends.
- Generate personalized financial insights.
- Provide budgeting suggestions.
- Detect unusual spending patterns where feasible.
- Generate contextual financial reminders and notifications.
- Use historical transaction data to improve personalization.

A conversational AI chatbot is not a mandatory MVP requirement. It may be considered for future development depending on available time and technical feasibility.

### 5.2 Optional Features

- Receipt scanning using OCR.
- Additional automatic transaction integrations.
- Support for additional historical transaction file formats.
- More advanced AI recommendations and analysis.

These features are conditional on development progress and technical feasibility.

### 5.3 Future Development

- Broader bank and e-wallet integrations.
- Additional notification and email synchronization capabilities.
- Voice-based transaction input.
- Investment monitoring.
- Advanced financial analytics.
- Conversational AI chatbot.
- Interface customization.
- More advanced financial planning features.

## 6. Financial Account and Balance Rules

### Account Management

Each account has:
- Account name.
- Account type.
- Initial balance.
- Current balance.
- Balance initialization date.

Supported account types include:
- Bank accounts.
- E-wallets.
- Cash.
- Other financial accounts where applicable.

### Initial Account Setup

During initial setup:
- Users must enter or confirm the actual current balance of each account.
- The entered balance becomes the account's initial balance in Habung.
- The system records the date when the initial balance is established.
- Users may import historical transactions to help the system understand their financial patterns.
- Imported historical transactions must not affect the initial balance.

### Balance Calculation

Current balance is calculated using operational transactions only:

Current Balance = Initial Balance + Income - Expenses + Transfers In - Transfers Out

Historical transactions are excluded from this calculation.

### Operational Transactions

Operational transactions are transactions that affect account balances and financial reports.

Examples:
- Manually recorded transactions.
- Transactions collected automatically from supported notifications.
- Transactions extracted from supported emails.
- Other supported transaction sources that represent actual account activity.

### Historical Transactions

Historical transactions are imported during initial setup to provide context for financial analysis.

Rules:
- Historical transactions are used for AI analysis and personalization.
- Historical transactions do not affect account balances.
- Historical transactions are excluded from operational income and expense totals.
- Historical transactions must be distinguishable from operational transactions.
- The application must inform users of this behavior before importing historical data.

### Internal Transfers

Transfers between accounts owned by the same user:
- Must reduce the source account balance.
- Must increase the destination account balance.
- Must not be counted as income.
- Must not be counted as expenses.

This prevents double-counting in financial reports.

## 7. User Stories

- As a user, I want to create multiple financial accounts so I can manage all my money in one application.
- As a user, I want to enter my current account balances so Habung starts with an accurate representation of my finances.
- As a user, I want to record transactions manually so I can track transactions from any platform.
- As a user, I want supported transactions to be collected automatically from notifications and emails so I can reduce manual work.
- As a user, I want to review and correct automatically collected transactions so my financial records remain accurate.
- As a user, I want to import historical transaction data so Habung can understand my financial habits.
- As a user, I want historical transactions to be used for analysis without changing my current account balances.
- As a user, I want transactions to be categorized automatically so I can understand my spending patterns.
- As a user, I want to manage budgets so I can control my expenses.
- As a user, I want to see my total balance and individual account balances so I can understand my financial condition.
- As a user, I want to receive personalized financial insights and recommendations based on my financial activity.

## 8. Risks and Dependencies

| Risk | Mitigation |
|---|---|
| Limited bank/e-wallet notification support | Maintain manual transaction input as a fallback |
| Inconsistent notification formats | Implement transaction parsing and validation |
| Limited email access or provider compatibility | Support only authorized and technically feasible email sources |
| Duplicate transactions from multiple sources | Implement duplicate detection and transaction review |
| Inaccurate AI categorization | Allow user confirmation and correction |
| Incorrect account balances | Separate historical and operational transactions and apply consistent balance rules |
| Incompatible historical export formats | Start with selected structured file formats |
| AI API limitations or costs | Limit AI usage and prioritize essential analysis |
| Limited development time | Prioritize core MVP functionality and validate technical feasibility early |

## 9. Release Plan

The initial release prioritizes:

1. Onboarding and account management.
2. Initial account balance setup.
3. Manual transaction recording.
4. Automatic transaction collection from supported notifications and emails.
5. Historical transaction import for financial analysis.
6. AI-based transaction categorization.
7. Budget management.
8. Financial dashboard.
9. Basic AI-generated financial insights and recommendations.

Receipt scanning, broader integrations, and advanced AI capabilities are conditional features, not release blockers.