# Software Requirements Specification (SRS)

# 1. Introduction

## 1.1 Purpose

This Software Requirements Specification (SRS) defines the functional and non-functional requirements of Habung, an AI-powered personal finance management application for Android.

This document translates the product objectives and scope defined in the PRD into requirements that can guide system design, implementation, and testing.

## 1.2 Product Scope

Habung helps users manage their personal finances by consolidating financial accounts, recording transactions, monitoring budgets and savings goals, and providing AI-powered financial insights and proactive assistance.

The application supports the following primary transaction input methods:

- Manual transaction entry.
- Automatic transaction collection from supported Android notifications and emails.
- Receipt and bill photo extraction using OCR to help prefill transaction details.
- Historical transaction import from supported file formats.

Habung uses transaction data to provide financial summaries, categorization, budget monitoring, savings progress, and personalized insights.

## 1.3 Definitions

| Term | Definition |
|---|---|
| Financial Account | A user's bank account, e-wallet, cash account, or other supported financial account tracked in Habung. |
| Operational Transaction | A transaction that affects the account balance and operational financial summaries once posted. |
| Historical Transaction | Imported transaction data used for financial analysis and personalization, without affecting current balances or operational totals. |
| Initial Balance | The account balance entered or confirmed by the user during account setup. |
| Pending Review | A detected transaction that requires user verification before being recorded as an operational transaction. |
| Transaction Parsing | The process of extracting transaction information from notifications, emails, receipt OCR text, or imported files. |
| Transaction Categorization | The process of assigning a transaction to a financial category. |
| Internal Transfer | A movement of funds between two financial accounts owned by the same user. |
| Cash Withdrawal | A transfer of funds from a bank/e-wallet account to physical cash, represented through the user's Cash account. |
| Duplicate Transaction | A transaction that has already been recorded or detected previously. |
| Receipt Attachment | A receipt or bill photo/document attached to a transaction as supporting documentation. |
| Savings Goal | A user-defined savings target with planned contributions and tracked progress. |
| Custom Category | A category created or customized by a user in addition to default categories. |

---

# 2. Overall System Description

## 2.1 Product Perspective

Habung is an Android application supported by backend services, a database, and external AI services.

The system consists of the following major components:

1. **Android Application**
   - User interface.
   - Account and transaction management.
   - Notification access integration.
   - Email account authorization.
   - Receipt/bill photo capture and selection.
   - Historical transaction import.
   - Local reminders and notification delivery.

2. **Backend Services**
   - User data management.
   - Transaction processing.
   - Data validation.
   - Budget, savings, and financial calculations.
   - AI service integration.
   - Integration synchronization and parsing.

3. **Database**
   - User profiles.
   - Financial accounts.
   - Transactions and Pending Review records.
   - Historical transactions.
   - Budgets and savings goals.
   - Categorization data and user feedback.
   - Receipt attachments metadata.
   - Financial insights and reminders.

4. **External Integrations**
   - Android Notification Listener Service.
   - Gmail API or other supported email integrations.
   - OCR capability for receipt/bill photos.
   - External AI API.

## 2.2 User Classes

The system is intended for individuals who want to manage their personal finances, including:

- Students.
- Young professionals.
- Individuals living away from their families.
- Individuals currently managing finances through spreadsheets or manual records.

All target segments are considered relevant to the MVP.

## 2.3 Operating Environment

- Platform: Android.
- Network: Internet connection required for backend synchronization, email integration, and external AI services.
- Local capabilities: Manual transaction entry, supported notification processing, local reminder scheduling, and local receipt photo capture/OCR initiation.
- External services: Backend infrastructure, database, email APIs, OCR capability, and AI APIs.

Specific minimum Android version and device requirements must be determined during technical design.

---

# 3. Functional Requirements

## 3.1 User Onboarding

| ID | Requirement |
|---|---|
| FR-001 | The system shall allow users to register and access their Habung account. |
| FR-002 | The system shall allow users to provide basic financial profile information during onboarding, including optional personalization information such as residence location, daily needs, spending habits, and financial preferences. |
| FR-003 | The system shall guide users through initial financial account, category, budget, and savings goal setup. |
| FR-004 | The system shall allow users to skip optional onboarding information. |
| FR-005 | The system shall allow users to update their profile information and preferences. |

## 3.2 Financial Account Management

| ID | Requirement |
|---|---|
| FR-006 | The system shall allow users to create multiple financial accounts. |
| FR-007 | The system shall support different account types, including bank accounts, e-wallets, and cash accounts. |
| FR-008 | The system shall allow users to provide an account name, account type, and initial balance. |
| FR-009 | The system shall record the initial balance and its initialization date. |
| FR-010 | The system shall display the current balance of each financial account. |
| FR-011 | The system shall allow users to edit account information. |
| FR-012 | The system shall allow users to deactivate or remove an account, subject to transaction-history integrity rules. |

## 3.3 Transaction Management

| ID | Requirement |
|---|---|
| FR-013 | The system shall allow users to manually create income transactions. |
| FR-014 | The system shall allow users to manually create expense transactions. |
| FR-015 | The system shall allow users to record internal transfers between their financial accounts. |
| FR-016 | The system shall allow users to edit operational transaction details. |
| FR-017 | The system shall allow users to delete or void operational transactions. |
| FR-018 | The system shall support transaction attributes including amount, transaction type, date, account, category, description/notes, and receipt attachment reference where applicable. |
| FR-019 | The system shall display transaction history. |
| FR-020 | The system shall allow users to filter transactions by date, account, transaction type, and category. |

## 3.4 Automatic Transaction Collection

### Android Notifications

| ID | Requirement |
|---|---|
| FR-021 | The system shall request the user's authorization to access Android notifications through the system Notification Access settings. |
| FR-022 | The system shall process notifications only from supported and user-authorized financial applications. |
| FR-023 | The system shall attempt to extract transaction information from supported notifications. |
| FR-024 | The system shall identify transaction attributes including amount, date, transaction direction, and source account when available. |
| FR-025 | The system shall not assume that every notification contains sufficient information to create a transaction. |

### Email Integration

| ID | Requirement |
|---|---|
| FR-026 | The system shall allow users to connect supported email accounts through an authorized authentication flow. |
| FR-027 | The system shall retrieve relevant transaction-related emails from supported email providers. |
| FR-028 | The system shall process emails using supported sender, subject, and content patterns. |
| FR-029 | The system shall extract transaction information from supported email formats. |
| FR-030 | The system shall not request or store the user's email account password. |

### Receipt and Bill Photos

| ID | Requirement |
|---|---|
| FR-067 | The system shall allow users to capture or select a receipt or bill photo and attach it to a transaction. |
| FR-068 | The system shall attempt to extract transaction details such as merchant, amount, date, and description from receipt or bill photos using OCR to prefill a transaction draft. |
| FR-069 | The system shall present OCR-extracted details for user review and shall not automatically post a transaction when critical extracted fields are uncertain. |

### Transaction Validation

| ID | Requirement |
|---|---|
| FR-031 | The system shall validate extracted transaction data from notifications, emails, and receipt OCR before recording it as an operational transaction. |
| FR-032 | The system shall automatically record a detected transaction when its critical transaction fields are sufficiently reliable and duplicate validation passes. |
| FR-033 | The system shall place a detected transaction in Pending Review when one or more critical fields cannot be reliably identified. |
| FR-034 | Pending Review transactions shall not affect account balances or operational income and expense totals until confirmed by the user. |
| FR-035 | The system shall allow users to review, correct, confirm, or dismiss pending transactions. |
| FR-036 | The system shall detect potential duplicate transactions before creating operational records. |
| FR-037 | The system shall avoid processing unrelated notification and email content as financial transactions. |

## 3.5 Historical Transaction Import

| ID | Requirement |
|---|---|
| FR-038 | The system shall allow users to import historical transaction data from supported file formats. |
| FR-039 | The system shall validate imported file structure and transaction data. |
| FR-040 | The system shall inform users when an imported file contains unsupported or invalid data. |
| FR-041 | The system shall store imported historical transactions separately from operational transactions. |
| FR-042 | Historical transactions shall not affect current account balances. |
| FR-043 | Historical transactions shall not contribute to operational income and expense totals. |
| FR-044 | The system shall use historical transaction data for financial analysis and personalization where applicable. |

## 3.6 AI-Based Transaction Categorization

| ID | Requirement |
|---|---|
| FR-045 | The system shall automatically assign categories to supported operational and historical transactions where applicable. |
| FR-046 | The system shall use available transaction information to determine an appropriate category. |
| FR-047 | The system shall allow users to correct transaction categories. |
| FR-048 | The system shall support an uncategorized state when a reliable category cannot be determined. |
| FR-049 | The system shall use available historical financial data and user categorization feedback to improve the relevance of categorization and personalization where applicable. |
| FR-070 | The system shall allow users to create, edit, and archive custom categories. |
| FR-071 | The system shall use user category confirmations and corrections as reference for categorizing similar future transactions, while allowing users to override the result. |

## 3.7 Budget Management

| ID | Requirement |
|---|---|
| FR-050 | The system shall allow users to create budgets for supported expense categories, including custom categories. |
| FR-051 | The system shall allow users to define a budget amount and budget period of daily, weekly, or monthly. |
| FR-052 | The system shall calculate spending against the applicable budget using posted operational expenses. |
| FR-053 | The system shall display budget utilization. |
| FR-054 | The system shall provide budget status information based on recorded operational expenses. |
| FR-072 | The system shall provide budget alerts when spending approaches or exceeds defined budget limits. |
| FR-073 | The system shall provide AI-assisted budget recommendations based on user financial profile, preferences, needs, and spending patterns, presented as suggestions rather than guaranteed outcomes. |

## 3.8 Savings Goals

| ID | Requirement |
|---|---|
| FR-074 | The system shall allow users to create and update savings goals with a target amount, optional target date, and planned savings amount per day, week, or month. |
| FR-075 | The system shall allow users to record or confirm savings contributions and track progress toward each savings goal without modifying account balances unless an actual transfer or transaction is recorded. |

## 3.9 Cash Withdrawal and Cash Expenses

| ID | Requirement |
|---|---|
| FR-076 | The system shall allow users to record a cash withdrawal as an internal transfer from a source account to a Cash account, and such withdrawal shall not be counted as an expense by itself. |
| FR-077 | The system shall allow users to record or confirm cash spending from the Cash account as categorized operational expenses, preventing the withdrawal and the later cash spending from both being counted as expenses. |

## 3.10 Financial Dashboard

| ID | Requirement |
|---|---|
| FR-055 | The system shall display the user's total current balance. |
| FR-056 | The system shall display total operational income and expenses for a selected period. |
| FR-057 | The system shall display individual financial account balances. |
| FR-058 | The system shall display expense distribution by category. |
| FR-059 | The system shall display budget progress. |
| FR-060 | The system shall display financial summaries based on operational transaction data, including cash flow summaries and transaction history. |
| FR-061 | The system shall distinguish operational data from historical imported data when presenting financial information. |
| FR-080 | The system shall display savings goal progress on the dashboard. |

## 3.11 AI Financial Assistance and Reminders

| ID | Requirement |
|---|---|
| FR-062 | The system shall analyze available financial data to identify spending patterns. |
| FR-063 | The system shall generate personalized financial insights based on available transaction, budget, and savings data. |
| FR-064 | The system shall provide budget suggestions based on observed spending patterns where sufficient data is available. |
| FR-065 | The system may identify unusual spending patterns where sufficient data is available. |
| FR-066 | The system shall present AI-generated insights as informational assistance rather than guaranteed financial outcomes. |
| FR-078 | The system shall remind users about transactions that remain uncategorized, including an evening reminder where enabled by the user. |
| FR-079 | The system shall deliver financial notifications for relevant events such as new detected transactions, budget alerts, and savings goal progress, subject to user preferences. |
| FR-081 | The system shall allow users to enable, disable, or configure reminder and notification preferences. |

A conversational AI chatbot is not required for the MVP.

---

# 4. Business Rules

## 4.1 Account Balance Calculation

The current balance of an account shall be calculated using:

**Current Balance = Initial Balance + Income - Expenses + Transfers In - Transfers Out**

Only posted operational transactions shall be included in this calculation. Pending Review transactions, historical transactions, and savings goal tracking records shall be excluded.

## 4.2 Initial Balance

- The user must enter or confirm the actual current balance when setting up an account.
- The system shall record the initialization date.
- Operational transactions shall be applied according to their recorded dates and the account's initialization period.
- Operational transactions dated before the account's initialization date shall not be silently applied; the user must confirm the date/balance treatment, or the data shall be treated as historical import.
- Historical transactions imported for analysis shall not modify the initial balance.

## 4.3 Internal Transfers

- An internal transfer shall decrease the source account balance.
- The same transfer shall increase the destination account balance.
- Internal transfers shall not be classified as income or expenses.
- The system shall maintain the relationship between both sides of a transfer.
- Transfers shall be recorded atomically so both sides are posted or neither side is posted.

## 4.4 Historical Transactions

- Historical transactions shall be stored separately from operational transactions.
- Historical transactions shall be used only for analysis and personalization within the MVP.
- Historical transactions shall not affect current balances, operational income, or operational expenses.

## 4.5 Automatic Transaction Processing

The system shall distinguish between transaction extraction confidence and categorization confidence.

**Transaction extraction confidence:**
- If critical transaction fields are reliable and duplicate validation passes, the transaction may be recorded automatically.
- If critical transaction fields are uncertain, the transaction shall be placed in Pending Review.
- Pending Review transactions shall not affect account balances until confirmed.
- Receipt OCR extraction shall always be presented as a draft for user review when critical fields are uncertain, and user confirmation is required before posting OCR-created transactions.

**Categorization confidence:**
- If the category is reliable, the system shall assign it automatically.
- If the category is uncertain, the transaction may still be recorded when its critical fields are reliable, but it shall remain uncategorized or be flagged for category review.

The confidence threshold shall be determined through implementation and testing. It shall be configurable and shall not be assumed to be a fixed value before technical validation.

## 4.6 Duplicate Detection

The system shall check relevant transaction attributes before recording a detected transaction.

Potential matching attributes include:
- Account or transaction source.
- Amount.
- Transaction date and time.
- Transaction direction.
- Transaction reference or description, when available.

The exact matching logic shall be specified during technical design.

## 4.7 Category Learning

- When a user confirms or corrects a category, the system may record that feedback for the user's account.
- Learned categorization references shall apply preferentially to similar future transactions for the same user.
- User corrections shall not be treated as immutable rules; the user can change the category of any transaction at any time.
- Category learning shall not override the requirement that low-confidence extraction remains in Pending Review.

## 4.8 Cash Withdrawals

- A cash withdrawal shall be represented as a transfer from the source account to the user's Cash account.
- A withdrawal shall reduce the source account and increase the Cash account, and shall not be counted as an expense.
- Cash spending shall be recorded as an expense from the Cash account with a category.
- The system shall prevent the same withdrawal and its corresponding cash spending from both being counted as expenses.

## 4.9 Savings Goals

- Savings goals track targets and planned contributions.
- Savings contribution records are planning/tracking data and shall not modify account balances.
- Actual movement of funds between accounts shall be recorded as an internal transfer or operational transaction.
- Progress calculations shall be based on confirmed savings contributions.

## 4.10 Budget Periods and Calculations

- Budget periods shall support daily, weekly, and monthly definitions.
- Budget spending shall include posted operational expenses only.
- Pending Review, historical, and income transactions shall not count toward budget spending.
- Period boundaries shall be calculated using the user's configured timezone.

## 4.11 Receipt Attachments

- Receipt attachments are documentation linked to a transaction.
- Deleting or replacing an attachment shall follow user data retention rules and shall not silently alter posted transaction amounts.
- OCR results are suggestions and must be reviewable and editable by the user.

---

# 5. Non-Functional Requirements

## 5.1 Security

| ID | Requirement |
|---|---|
| NFR-001 | The system shall authenticate users before allowing access to their personal financial data. |
| NFR-002 | The system shall protect sensitive user data during transmission using secure communication protocols. |
| NFR-003 | The system shall securely store authentication credentials and integration tokens. |
| NFR-004 | The system shall request only permissions required for its functionality. |
| NFR-005 | The system shall not collect unrelated notification or email content intentionally. |
| NFR-024 | The system shall protect receipt attachments, notification payloads, email data, and AI inputs with access controls and shall avoid retaining data longer than required. |

## 5.2 Privacy

| ID | Requirement |
|---|---|
| NFR-006 | The system shall clearly explain why notification, email, and camera access are required. |
| NFR-007 | The system shall allow users to disconnect supported email integrations. |
| NFR-008 | The system shall provide users with control over connected financial data sources. |
| NFR-009 | The system shall minimize the amount of sensitive information transmitted to external services. |
| NFR-025 | The system shall respect user reminder and notification preferences, including timezone-aware scheduling and disabling of reminders. |

## 5.3 Performance

| ID | Requirement |
|---|---|
| NFR-010 | The application shall provide responsive interactions for common user actions. |
| NFR-011 | The application shall process supported transaction inputs without unnecessary delays. |
| NFR-012 | Dashboard calculations shall remain usable as transaction records increase. |
| NFR-022 | Long-running OCR, import, and AI operations shall not block core user interactions and shall provide progress or status feedback. |
| NFR-026 | Manual account and transaction operations shall remain usable offline or when external integrations are unavailable, with synchronization when connectivity returns. |

## 5.4 Reliability and Data Integrity

| ID | Requirement |
|---|---|
| NFR-013 | The system shall prevent invalid transaction data from being applied to account balances. |
| NFR-014 | The system shall preserve transaction consistency when editing or deleting operational transactions. |
| NFR-015 | The system shall prevent duplicate processing where duplicate detection can identify a match. |
| NFR-016 | The system shall handle unavailable external services without corrupting existing financial records. |
| NFR-017 | The system shall provide manual transaction entry as a fallback when automatic collection or OCR is unavailable. |
| NFR-021 | The system shall validate receipt attachment file type and size, handle upload failures with retry, and avoid corrupting transaction data if an attachment fails. |

## 5.5 Usability

| ID | Requirement |
|---|---|
| NFR-018 | The application shall provide clear navigation for account, transaction, budget, savings, and dashboard features. |
| NFR-019 | The application shall provide understandable feedback for invalid input and failed operations. |
| NFR-020 | The application shall clearly distinguish pending transactions from confirmed operational transactions. |
| NFR-023 | The application shall clearly show when a category was suggested by AI or learned from user feedback and shall allow manual override. |

---

# 6. Data Requirements

The system is expected to manage the following primary data entities. Detailed column types, constraints, and indexes are defined in TDD §5.2.

| Entity | Required Data Elements | Notes |
|---|---|---|
| User | User ID; name; email; authentication information; profile preferences; optional onboarding personalization information; created date | Supports FR-001–FR-005. |
| Financial Account | Account ID; user ID; account name; account type (bank, e-wallet, cash, other); initial balance; initialization date; current status | Supports FR-006–FR-012 and balance rules in §4.1–§4.2. |
| Transaction | Transaction ID; user ID; account ID; amount; transaction type; transaction date; category ID; description/notes; input source; processing status; transfer group/reference; source reference and extraction confidence; categorization confidence/reference; receipt attachment reference; created date; updated date | Operational and Pending Review transactions. Pending transactions must be distinguishable and excluded from balances until posted. |
| Historical Transaction | Historical transaction ID; user ID; imported file reference/import batch; account reference; amount; transaction type; transaction date; category; description | Stored separately from operational transactions; analysis-only. |
| Budget | Budget ID; user ID; category ID; budget amount; period type (daily, weekly, monthly); effective period/start and end date; created date | Supports budget utilization, status, and alerts. |
| Category | Category ID; user ID (null for system categories); category name; category type; category description; custom category indicator; status | Supports both system and custom categories. |
| Integration Source | Integration ID; user ID; provider; integration type; authorization status; last synchronization date | Stores authorized integration metadata; tokens are sensitive data. |
| Receipt Attachment | Attachment ID; transaction ID; user ID; storage reference; file type and size; OCR extraction status/result reference; created date | Access-controlled private storage; may exist before being linked to a transaction. |
| Savings Goal | Savings goal ID; user ID; name; target amount; optional target date; planned contribution amount and period; status; created date | Tracking only; does not modify account balances by itself. |
| Savings Contribution | Contribution ID; savings goal ID; user ID; amount; contribution date; status; created date | Confirmed contributions drive progress calculation; no automatic ledger effect. |
| Categorization Feedback | Feedback ID; user ID; transaction reference; suggested category; confirmed/corrected category; merchant/description pattern reference; created date | Used to improve categorization of similar future transactions. |
| Reminder and Notification Preferences | User ID; reminder type; enabled flag; preferred time/timezone; updated date | Used for evening reminders, budget alerts, new transaction notices, and savings progress notices. |

The final database schema and relationships shall be defined in the Technical Design Document.

---

# 7. External Interface Requirements

## 7.1 Android Notification Access

- The system shall use Android's Notification Listener Service for supported notification collection.
- The user shall explicitly enable Notification Access through Android system settings.
- The system shall filter notifications based on supported application sources.
- Notification formats and available information may vary by provider.

## 7.2 Email Integration

- The system shall use an authorized integration method such as Gmail API with OAuth 2.0 for supported Gmail accounts.
- The system shall not request the user's email password.
- The system shall retrieve relevant transaction emails using supported filtering and parsing rules.
- Required API scopes and provider verification requirements shall be evaluated during implementation.

## 7.3 AI Integration

- The system shall communicate with an external AI service through a defined integration interface.
- The system shall send only the data necessary for the requested AI function.
- The system shall handle AI service failures without preventing basic account and transaction management.

## 7.4 Receipt OCR

- The system shall allow receipt/bill photo acquisition through camera capture or supported image selection.
- The system shall use an OCR capability to extract text from receipt/bill images for transaction prefill.
- OCR results shall remain editable and subject to user confirmation where required.

## 7.5 Reminder and Notification Delivery

- The system shall support local reminders and may support server-triggered notifications through platform push services.
- Reminder scheduling shall respect the user's configured timezone and notification preferences.

---

# 8. Acceptance Criteria

The MVP shall be considered functionally acceptable when the following conditions are met:

| ID | Acceptance Criterion |
|---|---|
| AC-01 | A user can register and complete the required onboarding flow. |
| AC-02 | A user can create multiple financial accounts and set initial balances. |
| AC-03 | A user can manually record income, expenses, and internal transfers. |
| AC-04 | Account balances are calculated correctly based on posted operational transactions. |
| AC-05 | Supported notifications can be detected and processed after the user grants Notification Access. |
| AC-06 | Supported transaction emails can be retrieved through an authorized email integration. |
| AC-07 | Uncertain detected transactions are placed in Pending Review and do not affect balances before confirmation. |
| AC-08 | Reliable detected transactions can be recorded automatically without requiring manual confirmation. |
| AC-09 | Potential duplicate transactions are checked before operational recording. |
| AC-10 | Users can import supported historical transaction files. |
| AC-11 | Historical transactions do not affect account balances or operational income and expense totals. |
| AC-12 | Supported operational and historical transactions can be categorized automatically. |
| AC-13 | Users can create custom categories and correct transaction categories manually. |
| AC-14 | Users can create budgets with daily, weekly, or monthly periods and view budget utilization and alerts. |
| AC-15 | The dashboard displays account balances, income, expenses, category summaries, cash flow, and savings goal progress. |
| AC-16 | The system can generate basic AI-powered financial insights, budget recommendations, and reminders from available data. |
| AC-17 | Core manual finance-management functionality remains usable when external integrations are unavailable. |
| AC-18 | Users can capture or select receipt/bill photos, extract details via OCR to prefill drafts, review or edit results, and attach receipts to transactions. |
| AC-19 | User category confirmations and corrections are used as reference for similar future transactions and remain overrideable. |
| AC-20 | Users can create savings goals and track progress without automatically changing account balances. |
| AC-21 | Cash withdrawals are recorded as transfers to Cash and are not counted as expenses until confirmed spending is recorded. |
| AC-22 | Users receive reminders for uncategorized transactions, including evening reminders when enabled, and can configure reminder preferences. |
| AC-23 | Users can view and manage receipt attachments within transaction details. |

---

# 9. Requirements and Technical Constraints

The following items require technical validation before implementation commitments are finalized:

- Minimum supported Android version.
- Supported bank and e-wallet notification sources.
- Supported email providers, authorization scopes, and provider verification requirements.
- Supported historical import file formats.
- Supported receipt image formats and OCR capability/accuracy.
- Transaction parsing rules for each supported source.
- Duplicate detection logic.
- Confidence thresholds for automatic transaction processing and categorization.
- Reminder scheduling and background execution constraints on Android.
- Backend and database architecture.
- Receipt attachment storage and retention strategy.
- AI service selection, usage limits, and cost constraints.

These constraints shall be refined in the Technical Design Document and during implementation testing.

---

# 10. Out of Scope for MVP

The following capabilities are excluded from the initial MVP unless implementation time and technical feasibility allow otherwise:

- Investment portfolio monitoring.
- Voice-based transaction input.
- Broad bank and e-wallet integrations beyond validated MVP sources.
- Advanced or customizable interface preferences (such as sidebar/navigation customization).
- Advanced financial analytics and financial planning.
- Conversational AI chatbot.
- Advanced OCR extraction for complex receipts/bills not supported by initial OCR rules.
