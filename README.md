# Smart Market Basket

**Smart Market Basket** (`com.ArmanSharma.weightpricecalculator`) is a lightweight Android app built with **Kotlin** and **Jetpack Compose (Material 3)** for everyday grocery shopping. It calculates weight/volume-based prices, compares pack deals, manages an active shopping basket, and stores checkout history locally.

---

## Features

- **Calculator:** Calculate cost from quantity (`Weight/Volume → ₹`) or quantity from budget (`₹ → Weight/Volume`) across categories (*Vegetables, Fruits, Dairy, Groceries, Beverages, Other*) and units (`g`, `kg`, `mL`, `L`, `Packet`, `Piece`, `Dozen`).
- **Active Basket:** Add items, adjust quantities (`+`/`-`), edit item name/price, remove items, share formatted receipts via Android's share sheet, and checkout.
- **Deal Finder:** Compare two pack sizes and prices (**Pack A** vs **Pack B**) to see normalized unit rates, the cheaper option, and percentage savings.
- **History:** View past checkouts with timestamps, grand totals, per-category spending chips, item summaries, and receipt sharing.

---

## Implementation Steps

1. **Project Setup:** Configured a single-module Android app in Kotlin with Jetpack Compose, Material 3, edge-to-edge display, and dynamic theming (`ui/theme/`).
2. **Data Models & Local Persistence:** Defined `UnitType`, `RateBasis`, `CategoryMeta`, `CartItem`, and `PurchaseHistoryRecord`, backed by `BasketStorage` using `SharedPreferences` and `org.json` serialization.
3. **Tabbed Navigation:** Built `MainAppScaffold` with a `TopAppBar` and a 3-tab layout switching between `CalculatorScreen`, `DealComparisonScreen`, and `HistoryScreen`.
4. **Core Flows & Sharing:** Implemented reactive Compose state (`remember`, `mutableStateListOf`, `LaunchedEffect`), quick-preset chips, an edit `AlertDialog`, category breakdown aggregation on checkout, and `Intent.ACTION_SEND` for text receipts.

---

## Running the Application

### Prerequisites
- **Android Studio** (supporting AGP `9.4.1` and Kotlin `2.2.10`)
- **JDK 11+** and Android SDK (`compileSdk 37`, `minSdk 24`)
- An Android emulator or physical device (Android 7.0 / API 24+)

### Option 1: Android Studio
1. Open the project folder in Android Studio and wait for Gradle sync to finish.
2. Select an emulator or connected device.
3. Click **Run** (`app`).

### Option 2: Command Line (Gradle)
From the project root:
```bash
# Build debug APK
./gradlew assembleDebug

# Install on a connected device/emulator
./gradlew installDebug
```
*(On Windows PowerShell/CMD, use `.\gradlew.bat` instead of `./gradlew`.)*

---

## Key Concepts & Learning Outcomes

- **Jetpack Compose & Material 3:** Declarative UI with `Scaffold`, `TabRow`, `LazyColumn`, `ExposedDropdownMenuBox`, `Card`, `AlertDialog`, and dynamic color theming.
- **State Management:** Reactive UI updates using `remember`, `mutableStateOf`, `mutableStateListOf`, and `LaunchedEffect`.
- **Unit Normalization & Financial Math:** Converting between sub-units (`g`/`mL`) and base units (`kg`/`L`), bidirectional pricing, and percentage savings comparisons.
- **Local Persistence:** Storing structured cart and purchase history records offline with `SharedPreferences` and JSON (`JSONArray` / `JSONObject`).
- **Android Platform Integration:** Handling `edge-to-edge` insets, soft keyboard resizing (`adjustResize`), and implicit share intents (`Intent.ACTION_SEND`).
