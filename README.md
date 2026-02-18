# 🔒 Tank Lorry Lock Inventory & Asset Management System

An Android app to track physical locks used on Tank Lorries — replacing manual logbooks with a barcode-driven digital process.

---

## 🚀 Quick Setup (Android Studio)

### Step 1: Open in Android Studio
1. Clone or extract this project folder
2. Open Android Studio → **File → Open** → Select `TankLorryLockApp` folder
3. Wait for Gradle sync to complete

### Step 2: Firebase Setup (REQUIRED)
1. Go to [Firebase Console](https://console.firebase.google.com)
2. Create a new project: `TankLockManager`
3. Add an Android app with package name: `com.tanklockapp`
4. Download `google-services.json`
5. **Replace** `app/google-services.json` with the downloaded file
6. In Firebase Console → **Firestore Database** → Create database → Start in **test mode**
7. In Firebase Console → **Authentication** → Sign-in method → Enable **Anonymous** (optional)

### Step 3: Build & Run
1. Connect your Android device (API 26+ / Android 8.0+) or start an emulator
2. Click **Run ▶** in Android Studio

---

## 🔑 Login Credentials
| Username | Password |
|----------|----------|
| `admin`  | `admin`  |

---

## 📱 Features

### Dashboard
- Real-time stock summary (Healthy / Issued / Faulty / Repair counts)
- Quick-action cards for all 4 transaction types
- Pull-to-refresh

### Transaction Workflows
| Transaction | Action |
|-------------|--------|
| **New Receipt** | Scan barcode → Lock registered as Healthy in Store |
| **Issue to Vehicle** | Select vehicle → Scan lock → Issues if Healthy & vehicle has <2 locks |
| **Return / Damage** | Scan lock → Mark Good or Damaged → Status updated |
| **Send to Repair** | Scan Faulty lock → Status = Repair, Location = Vendor |

### Lock Inventory
- Full list with color-coded status badges
- Search by Lock ID (text or barcode scan)
- Override status (for system errors)

### Vehicle Management
- Add / Delete Tank Lorries
- Visual lock count progress bar (0/2, 1/2, 2/2)

### Reports & Audit Logs
- View today's or all logs
- Generate PDF daily report with:
  - Executive summary
  - Stock snapshot
  - Chronological transaction list
- Share/open PDF via any viewer app

---

## 🏗️ Architecture

```
app/
├── data/
│   ├── model/          # Lock, Vehicle, AuditLog data classes
│   └── repository/     # FirestoreRepository (all DB operations)
├── ui/
│   ├── auth/           # LoginActivity
│   ├── dashboard/      # DashboardFragment + ViewModel
│   ├── locks/          # LocksFragment + Adapter + ViewModel
│   ├── vehicles/       # VehiclesFragment + Adapter + ViewModel
│   ├── transactions/   # TransactionFragment + BarcodeScanActivity + ViewModel
│   └── reports/        # ReportsFragment + AuditLogAdapter + ViewModel
└── utils/
    ├── PdfReportGenerator.kt
    └── Extensions.kt
```

**Stack:** Kotlin · MVVM · Navigation Component · Firebase Firestore · CameraX + MLKit · iText PDF

---

## 🎨 Status Color Codes
| Status | Color | Meaning |
|--------|-------|---------|
| 🟢 Healthy | Green | Available in Store |
| 🟠 Issued | Amber | On a Tank Lorry |
| 🔴 Faulty | Red | Damaged, awaiting repair |
| 🟣 Repair | Purple | Sent to Vendor |

---

## ⚙️ Business Rules Enforced
- **Max-2 Constraint**: Blocks issuing to a vehicle already having 2 locks
- **Healthy-Only**: Only Healthy locks can be issued
- **No Duplicates**: Duplicate Lock IDs rejected
- **Immutable Audit Trail**: Every status change logged with timestamp, user, old/new state

---

## 📊 Firebase Collections

| Collection | Fields |
|------------|--------|
| `locks` | lockId, status, location, assignedVehicle, createdAt, updatedAt |
| `vehicles` | vehicleNumber, assignedLocks[], createdAt |
| `audit_logs` | timestamp, userId, transactionType, lockId, previousStatus, newStatus, previousLocation, newLocation, vehicleNumber, notes |

---

## 🔒 Firestore Security Rules
Deploy `firestore.rules` to Firebase Console for proper access control.

---

## 📦 Dependencies
- **Firebase Firestore** — Real-time sync database
- **CameraX + ML Kit Barcode** — Instant camera-based scanning
- **iText 7** — PDF report generation  
- **Navigation Component** — Fragment navigation
- **Material Components** — UI design system
