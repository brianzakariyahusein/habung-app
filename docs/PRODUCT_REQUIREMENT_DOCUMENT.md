# Product Requirements Document (PRD)

## 1. Product Overview

Habung (Halo Bung, Ayo Nabung) is an AI-powered personal finance management application designed to help users manage their financial activities, track transactions, monitor multiple financial accounts, and make better financial decisions.

The application combines manual transaction recording, automatic transaction collection through supported notification, email, and receipt-photo sources, and historical transaction imports. AI is used to categorize transactions, analyze financial patterns, learn from user confirmations, and provide personalized financial insights and recommendations.

Habung aims to provide users with a centralized overview of their financial condition without requiring them to manually manage every aspect of their finances. The product combines proactive, agentic assistance workflows (recognizing transactions, requesting confirmation when needed, sending reminders, and learning from user corrections) with traditional personal finance management features.

## 2. Problem Definition

Users often struggle to:
- Track daily income and expenses consistently.
- Manage money across multiple bank accounts, e-wallets, and cash.
- Categorize transactions manually.
- Monitor their financial condition in one place.
- Understand spending patterns and manage budgets.
- Maintain financial records when transaction information comes from different platforms.
- Gain useful insights from their historical financial data.
- Remember to complete records for uncategorized or cash expenses.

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
- Help users maintain consistent financial recording through proactive reminders and confirmation flows.

### Success Metrics
- Users can successfully complete onboarding.
- Users can create and manage multiple financial accounts.
- Users can establish their initial account balances.
- Users can record transactions manually.
- Supported notifications, emails, and receipt photos can be processed into transaction records.
- Users can import historical transaction data for financial analysis.
- Transactions are categorized correctly or can be corrected by users.
- Users can create and use custom categories.
- Category confirmations and corrections improve categorization of similar future transactions.
- Users can view their financial overview, cash flow, and account balances.
- Users can create and monitor daily, weekly, or monthly budgets by category.
- Users can set and monitor savings goals.
- Users receive relevant financial insights, budget suggestions, and proactive reminders.
- Users can record cash withdrawals and confirm how withdrawn cash is spent.

## 5. Product Scope

### 5.1 MVP Features

**A. Personalized Onboarding**
- Collect basic user information.
- Collect optional personalization information such as residence location, daily needs, spending habits, and financial preferences.
- Understand financial goals and preferences.
- Configure initial financial settings.
- Guide users through initial category, budget, and account setup.
- Allow users to establish their current account balances.
- Allow users to skip optional onboarding information.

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
- Edit and delete or void transactions.
- Support internal transfers between user-owned accounts.
- Support cash withdrawals as transfers from a source account to a Cash account, followed by user confirmation of how the withdrawn cash is spent.
- Attach receipt or bill photos to transactions as documentation.
- Support transaction notes and details.
- Display transaction history and allow filtering.
- Allow users to review and correct transaction information.

**D. Automatic Transaction Collection**
- Automatically detect and collect transaction information from supported bank and e-wallet notifications.
- Automatically extract transaction information from supported emails.
- Extract transaction information from receipt or bill photos using OCR to help prefill transaction details.
- Process collected information into transaction records.
- Identify relevant transaction details, such as amount, date, description, and account.
- Allow users to review and correct automatically collected and OCR-extracted transactions.
- Detect potential duplicate transactions to prevent duplicate records.
- Request necessary permissions before accessing notification, email, or camera data.
- Support manual transaction recording when automatic collection or OCR is unavailable.

Automatic collection through notifications, emails, and receipt photos is a core MVP objective. However, actual platform coverage depends on technical feasibility, Android permissions, OCR accuracy, and the availability and format of transaction information from each provider.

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
- Allow users to create, edit, and archive custom categories.
- Support an uncategorized state when a reliable category cannot be determined.
- Apply categorization to both operational and historical transactions where applicable.
- Use transaction descriptions, historical patterns, and previous user confirmations or corrections to improve categorization of similar transactions.

**G. Budget Management**
- Create budgets based on spending categories.
- Define budget periods of daily, weekly, or monthly.
- Define budget amounts for each category and period.
- Receive AI-assisted budget recommendations based on user financial conditions, needs, and spending patterns.
- Monitor budget utilization and display remaining budget.
- Provide alerts when spending approaches or exceeds budget limits.

**H. Savings Goals**
- Create savings goals with a target amount and optional target date.
- Define planned savings amounts per day, week, or month.
- Track progress toward each savings goal.
- Display savings progress in the financial dashboard.
- Allow users to update or complete savings goals.

Savings goal progress is a planning and tracking feature. It does not modify account balances unless the user records an actual transfer or transaction between accounts.

**I. Financial Dashboard**
- Display total balance across all accounts.
- Display total operational income and expenses for a selected period.
- Display individual account balances.
- Display expense breakdown by category.
- Display cash flow summaries, transaction history, and financial activity summaries.
- Display monthly budget progress and budget status.
- Display savings goal progress.
- Display AI-generated financial insights and recommendations.
- Display receipt attachments on transaction details.
- Clearly distinguish operational data from historical imported data.

Historical transactions must be excluded from operational balance and income/expense calculations.

**J. AI Financial Assistance**
- AI primarily works in the background to process financial data and generate useful information for users.
- Core capabilities:
  - Analyze income and expense patterns and cash flow.
  - Identify spending habits and trends.
  - Generate personalized financial insights.
  - Provide budgeting suggestions and budget recommendations based on user conditions.
  - Detect unusual spending patterns where feasible.
  - Generate contextual financial reminders and notifications, including reminders for uncategorized transactions and an evening reminder to complete the day's records.
  - Notify users about budget alerts and savings goal progress.
  - Use historical transaction data and user category confirmations to improve personalization.

A conversational AI chatbot is not a mandatory MVP requirement. It may be considered for future development depending on available time and technical feasibility.

### 5.2 Optional Features

- Advanced OCR extraction for complex receipts or bills.
- Additional automatic transaction integrations.
- Support for additional historical transaction file formats.
- More advanced AI recommendations and analysis.

These features are conditional on development progress and technical feasibility.

### 5.3 Post-MVP and Future Development

The following features are explicitly outside the MVP and planned for later stages:

- Investment monitoring, including recording investment assets and tracking changes in value over time.
- Voice-based transaction input using voice notes.
- More advanced or customizable interface preferences, such as navigation bar or sidebar selection and configurable visible menus.
- Concurrent notification and email provider support beyond those validated for MVP.
- Additional synchronization capabilities and advanced proactive reminders.
- Advanced financial analytics and financial planning.
- Conversational AI chatbot.

### 5.4 Feature Status Summary

| Feature | Status |
|---|---|
| Personalized onboarding (location, needs, preferences, optional skip) | MVP |
| Multiple accounts, initial balances, internal transfers | MVP |
| Manual income/expense recording and editing | MVP |
| Notification and email transaction collection | MVP |
| Receipt/bill photo OCR and receipt attachments | MVP |
| Historical transaction import (analysis-only, no balance impact) | MVP |
| AI categorization, custom categories, and learning from user confirmations | MVP |
| Daily, weekly, and monthly budgets by category with AI budget recommendations | MVP |
| Savings goals and progress tracking | MVP |
| Cash withdrawal recording and cash-spending confirmation | MVP |
| Dashboard, cash flow, budget progress, and AI insights/reminders | MVP |
| Pending Review and duplicate detection | MVP |
| Investment monitoring | Future |
| Voice-based transaction input | Future |
| Customizable interface | Future |
| Conversational AI chatbot | Future |
| Advanced analytics, integrations, and financial planning | Future |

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

A Cash account may be created to represent physical cash, including funds obtained from cash withdrawals.

### Initial Account Setup

During initial setup:
- Users must enter or confirm the actual current balance of each account.
- The entered balance becomes the account's initial balance in Habung.
- The system records the date when the initial balance is established.
- Users may import historical transactions to help the system understand their financial patterns.
- Imported historical transactions must not affect the initial balance.
- Operational transactions dated before the initial balance date must not be silently applied to the balance; the system must confirm the transaction date/balance treatment or route the data to historical import.

### Balance Calculation

Current balance is calculated using operational transactions only:

Current Balance = Initial Balance + Income - Expenses + Transfers In - Transfers Out

Historical transactions and Pending Review transactions are excluded from this calculation.

### Operational Transactions

Operational transactions are transactions that affect account balances and financial reports once confirmed or automatically posted.

Examples:
- Manually recorded transactions.
- Transactions collected automatically from supported notifications.
- Transactions extracted from supported emails.
- Transactions created from receipt OCR after user confirmation.
- Other supported transaction sources that represent actual account activity.

### Historical Transactions

Historical transactions are imported to provide context for financial analysis.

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

### Cash Withdrawals

- A cash withdrawal from a bank account or e-wallet to physical cash is recorded as an internal transfer to the user's Cash account, not as an expense.
- The withdrawal reduces the source account balance and increases the Cash account balance.
- Users must be able to confirm how withdrawn cash was spent by recording or confirming cash expenses from the Cash account.
- Confirmed cash expenses reduce the Cash account balance, are assigned a category, and count as operational expenses.
- The withdrawal itself and the later confirmed cash spending must not both be counted as expenses.

### Pending Review

- Transactions in Pending Review do not affect account balances or operational income and expense totals.
- Users may confirm, correct, or dismiss pending transactions.
- Only confirmed or automatically posted operational transactions affect balances and operational reports.

### Savings Goals

- Savings goals track planned savings targets and progress.
- Savings goal contributions are tracking records and do not change account balances by themselves.
- Actual movements of funds between accounts remain internal transfers or operational transactions.

### Receipt Attachments

- Receipt or bill photos may be attached to operational or pending transactions.
- Attachment processing must not automatically post a transaction without user confirmation when OCR data is uncertain.

## 7. User Stories

- As a user, I want to create multiple financial accounts so I can manage all my money in one application.
- As a user, I want to enter my current account balances so Habung starts with an accurate representation of my finances.
- As a user, I want to record transactions manually so I can track transactions from any platform.
- As a user, I want supported transactions to be collected automatically from notifications and emails so I can reduce manual work.
- As a user, I want to scan or upload a receipt photo so Habung can prefill transaction details and keep the receipt attached.
- As a user, I want to review and correct automatically collected or OCR-extracted transactions so my financial records remain accurate.
- As a user, I want to import historical transaction data so Habung can understand my financial habits.
- As a user, I want historical transactions to be used for analysis without changing my current account balances.
- As a user, I want transactions to be categorized automatically so I can understand my spending patterns.
- As a user, I want to create custom categories so Habung matches my personal spending needs.
- As a user, I want Habung to learn from my category corrections so similar transactions are categorized correctly in the future.
- As a user, I want to manage daily, weekly, and monthly budgets so I can control my expenses.
- As a user, I want AI-assisted budget recommendations so I can plan realistic spending limits.
- As a user, I want to create savings goals and track progress so I can stay motivated to save.
- As a user, I want to record cash withdrawals and confirm how I spend the cash so my expenses are tracked accurately.
- As a user, I want reminders for uncategorized transactions and budget alerts so I can maintain consistent records.
- As a user, I want to see my total balance and individual account balances so I can understand my financial condition.
- As a user, I want to receive personalized financial insights and recommendations based on my financial activity.

## 8. Risks and Dependencies

| Risk | Mitigation |
|---|---|
| Limited bank/e-wallet notification support | Maintain manual transaction input as a fallback |
| Inconsistent notification formats | Implement transaction parsing, validation, and configurable parser versions |
| Limited email access or provider compatibility | Support only authorized and technically feasible email sources; evaluate OAuth verification requirements early |
| Duplicate transactions from multiple sources | Implement duplicate detection and transaction review |
| Inaccurate AI categorization | Allow user confirmation and correction; learn from corrections; keep uncategorized state |
| Incorrect account balances | Separate historical and operational transactions and apply consistent balance rules |
| OCR inaccuracy on receipt photos | Require user review of extracted fields; support manual edits and fallback |
| Receipt uploads consume storage or fail on poor networks | Validate files, compress images, retry uploads, and allow offline draft retention |
| Incompatible historical export formats | Start with selected structured file formats |
| AI API limitations or costs | Limit AI usage, batch analysis, cache results, and prioritize essential analysis |
| Limited development time | Prioritize core MVP functionality and validate technical feasibility early |
| Privacy concerns around notification/email/receipt data | Minimize transmitted data, request permission with clear rationale, secure tokens and attachments |

## 9. Release Plan

The initial release prioritizes:

1. Onboarding and account management.
2. Initial account balance setup.
3. Manual transaction recording, internal transfers, and cash withdrawal handling.
4. Automatic transaction collection from supported notifications and emails.
5. Receipt photo OCR, receipt attachments, and historical transaction import.
6. AI-based transaction categorization, custom categories, and confirmation learning.
7. Daily, weekly, and monthly budget management with AI budget recommendations.
8. Savings goals.
9. Financial dashboard and cash flow analysis.
10. Basic AI-generated financial insights, notifications, and reminders.

Investment monitoring, voice-based input, customizable interface, conversational AI chatbot, broader integrations, and advanced AI capabilities are post-MVP features, not release blockers.
