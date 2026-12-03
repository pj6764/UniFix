# UniFix - Campus Issue Resolution System

UniFix is a desktop and web-enabled Java application built using Core Java (Swing), Jakarta Servlets, and MySQL. It gives university students a shared platform to report campus facility issues (such as Wi-Fi outages, hostel repairs, mess hygiene, or water leaks) and upvote existing complaints. Administrators get a prioritized queue sorted by student upvotes, live summary metrics, and CSV reporting so resources go to the most urgent problems first.

---

## Tech Stack

- **Language:** Java (JDK 17 or newer)
- **Desktop GUI:** Java Swing (System Look-and-Feel with custom high-contrast button styling)
- **Web Module:** Jakarta Servlet 6.0 (`jakarta.servlet-api-6.0.0.jar`) hosted via an embedded `HttpServer` servlet bridge (`WebServerLauncher.java`) or standard `web.xml` deployment
- **Database:** MySQL 8.0 with JDBC (`mysql-connector-j-8.3.0.jar`)
- **Architecture:** MVC / DAO pattern with custom checked exceptions and interface contracts

---

## Key Features

### Desktop Application (Java Swing)
- **Student Portal (`StudentDashboard`):**
  - Browse campus issues sorted by upvote count, with a **real-time search bar** to filter by title, location, category, or reporter as you type.
  - Upvote unresolved complaints (one vote per student enforced via synchronized transactions and a database `UNIQUE` constraint).
  - Submit new issue tickets through a validated modal dialog (`Hostel`, `Mess`, `IT`, `Sanitation`, `Infrastructure`).
  - Double-click any row to inspect full details; background daemon auto-refresh syncs live counts every 20 seconds.
- **Admin Portal (`AdminDashboard`):**
  - **Live Summary Banner** displaying real-time counts for `Total Issues`, `Pending`, `In Progress`, `Resolved`, and `Top Category`.
  - Filter issues dynamically by category, status, or instant keyword search.
  - Transition issue statuses (`PENDING` -> `IN_PROGRESS` -> `RESOLVED`).
  - **Export Report (CSV):** Export the currently filtered issue list to a timestamped `.csv` file using `JFileChooser` and `BufferedWriter`.

### Web Companion Portal (Jakarta Servlets)
- **Login & Session Management (`LoginServlet`):** Authenticates users against MySQL via `UserDAO`, creates and tracks `HttpSession` state, and handles `/login?action=logout` session invalidation.
- **Issues Portal (`IssueServlet`):** Serves an HTML dashboard protected by session checks, renders live metrics, handles `GET` category/status filtering, and processes `POST` form submissions for reporting issues, upvoting, updating status (Admin), and deleting tickets (Admin).
- **Servlet Lifecycle:** Explicitly implements and logs `init()`, `doGet()`, `doPost()`, and `destroy()`.

---

## Project Structure

```
UniFix/
├── lib/
│   ├── mysql-connector-j-8.3.0.jar   # MySQL JDBC driver
│   ├── jakarta.servlet-api-6.0.0.jar # Jakarta Servlet 6.0 API
│   ├── download_driver.ps1           # PowerShell helper to fetch JDBC driver
│   └── README.txt                    # Library setup notes
├── sql/
│   └── schema.sql                    # Database tables, foreign keys, and seed data
├── web/
│   └── WEB-INF/
│       └── web.xml                   # Standard Jakarta EE deployment descriptor
├── src/
│   ├── Main.java                     # Swing desktop entry point
│   ├── config/
│   │   └── DatabaseConnection.java   # Singleton JDBC connection & lifecycle helpers
│   ├── exceptions/
│   │   ├── UniFixDatabaseException.java # Checked exception for SQL/connection errors
│   │   └── DuplicateVoteException.java  # Checked exception for repeat vote attempts
│   ├── models/
│   │   ├── BaseEntity.java           # Abstract base class (id, createdAt, getSummary())
│   │   ├── User.java                 # User entity extending BaseEntity
│   │   └── Issue.java                # Issue entity extending BaseEntity
│   ├── dao/
│   │   ├── UserDAOInterface.java     # User DAO contract interface
│   │   ├── UserDAO.java              # User authentication & registration queries
│   │   ├── IssueDAOInterface.java    # Issue DAO contract interface
│   │   └── IssueDAO.java             # Synchronized transactional CRUD & analytics
│   ├── ui/
│   │   ├── UIUtils.java              # High-contrast button factory using BasicButtonUI
│   │   ├── LoginFrame.java           # Tabbed login & registration window
│   │   ├── StudentDashboard.java     # Student feed, search, upvote, auto-refresh
│   │   └── AdminDashboard.java       # Summary banner, CSV export, search, status updates
│   └── web/
│       ├── LoginServlet.java         # Web authentication & HttpSession servlet
│       ├── IssueServlet.java         # Web issue feed & POST form handler servlet
│       └── WebServerLauncher.java    # Embedded HttpServer servlet runner (port 8080)
├── .gitignore
└── README.md
```

---

## How to Set Up and Run

### 1. Database Setup
1. Make sure MySQL is running on `localhost:3306`.
2. Import the schema and sample seed data:
   ```bash
   mysql -u root -p < sql/schema.sql
   ```
   *(Or open `sql/schema.sql` in MySQL Workbench and execute it.)*

### 2. Configure Database Credentials (Optional)
By default, `DatabaseConnection.java` connects to `localhost:3306/unifix_db` using user `root` and password `i@mpranav`. You can override credentials without editing source code:
- **Windows PowerShell:**
  ```powershell
  $env:UNIFIX_DB_PASSWORD="your_password"
  ```
- **macOS / Linux:**
  ```bash
  export UNIFIX_DB_PASSWORD="your_password"
  ```
- **JVM System Property:**
  ```bash
  java -Ddb.password=your_password -cp "lib/*;bin" Main
  ```

### 3. Compile All Modules

**Windows (PowerShell):**
```powershell
Get-ChildItem -Recurse -Filter *.java src | ForEach-Object { $_.FullName } | Set-Content sources.txt
mkdir -Force bin
javac -cp "lib/*" -d bin "@sources.txt"
Remove-Item sources.txt
```

**macOS / Linux:**
```bash
find src -name "*.java" > sources.txt
mkdir -p bin
javac -cp "lib/*" -d bin @sources.txt
rm sources.txt
```

### 4. Run the Desktop App OR the Web Servlet Portal

**Option A — Launch the Java Swing Desktop App:**
```powershell
# Windows:
java -cp "lib/*;bin" Main

# macOS / Linux:
java -cp "lib/*:bin" Main
```

**Option B — Launch the Jakarta Servlet Web Companion:**
```powershell
# Windows:
java -cp "lib/*;bin" web.WebServerLauncher

# macOS / Linux:
java -cp "lib/*:bin" web.WebServerLauncher
```
Then open your browser to:
`http://localhost:8080/login`

*(Test with `alice@college.edu` / `student123` or `admin@college.edu` / `admin123`. You can also deploy the compiled classes alongside `web/WEB-INF/web.xml` to Apache Tomcat 10+.)*

---

## Default Login Credentials

| Role | Email | Password | Access |
| :--- | :--- | :--- | :--- |
| **Admin** | `admin@college.edu` | `admin123` | `AdminDashboard` / Admin Web Portal |
| **Student (Alice)** | `alice@college.edu` | `student123` | `StudentDashboard` / Student Web Portal |
| **Student (Bob)** | `bob@college.edu` | `student123` | `StudentDashboard` / Student Web Portal |

---

## Course Evaluation Checklist (Review 1 & Review 2 Rubric)

| Rubric Criterion | Where It Is Implemented | How It Works |
| :--- | :--- | :--- |
| **OOP (Inheritance, Polymorphism, Interfaces, Exceptions)** | `models/BaseEntity.java`, `models/User.java`, `models/Issue.java`, `exceptions/*.java`, `dao/*Interface.java` | `User` and `Issue` extend abstract `BaseEntity` and override `getSummary()` and `toString()`. DAOs implement formal interfaces and throw custom checked exceptions (`UniFixDatabaseException`, `DuplicateVoteException`). |
| **Collections & Generics** | `dao/IssueDAO.java`, `ui/AdminDashboard.java`, `ui/StudentDashboard.java` | Uses `List<Issue>`, `ArrayList<Issue>`, `Map<String, Integer>` for status analytics, `List<Object>` for dynamic query binding, `JComboBox<String>`, and `SwingWorker<List<Issue>, Void>`. |
| **Multithreading & Synchronization** | `Main.java`, `ui/*Dashboard.java`, `dao/IssueDAO.java`, `config/DatabaseConnection.java` | Launches UI on the EDT (`SwingUtilities.invokeLater()`), loads DB queries asynchronously via `SwingWorker`, syncs live counts with a daemon `ScheduledExecutorService`, and guards `upvoteIssue()` with `synchronized (VOTE_LOCK)`. |
| **Database Operations & JDBC Lifecycle** | `config/DatabaseConnection.java`, `dao/IssueDAO.java`, `dao/UserDAO.java` | Connection validation (`isConnectionValid()`), automatic stale-connection recovery, resource cleanup helpers (`closeQuietly`), and analytical queries (`getIssueCountByStatus()`, `getTopCategory()`). |
| **JDBC CRUD, PreparedStatements & Transactions** | `dao/IssueDAO.java`, `dao/UserDAO.java` | Full CRUD using parameterised `PreparedStatement` queries (`?`). `createIssue()` and `upvoteIssue()` use `setAutoCommit(false)`, `commit()`, and `rollback()` to keep vote counts atomic. |
| **Servlet Implementation (Review 2)** | `web/LoginServlet.java`, `web/IssueServlet.java`, `web/WebServerLauncher.java`, `web/WEB-INF/web.xml` | Implements `HttpServlet` lifecycle (`init()`, `doGet()`, `doPost()`, `destroy()`), tracks authenticated sessions with `HttpSession`, and processes HTML forms reusing `UserDAO` and `IssueDAO`. |
| **Innovation & Extra Effort** | `ui/AdminDashboard.java`, `ui/StudentDashboard.java`, `ui/UIUtils.java` | Adds CSV report export (`BufferedWriter` + `JFileChooser`), a live status summary banner, instant keyword search (`DocumentListener`), and OS-independent high-contrast buttons. |
