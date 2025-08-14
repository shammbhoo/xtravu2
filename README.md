# Xtravu2 Android App with Supabase Integration

This Android application is built with Jetpack Compose and integrates Supabase for backend services including authentication, database, real-time subscriptions, and file storage.

## Features

- **Authentication**: User sign-up, sign-in, and sign-out
- **Real-time Database**: PostgreSQL database with real-time subscriptions
- **File Storage**: Upload, download, and manage files
- **Modern UI**: Built with Jetpack Compose and Material 3
- **Dependency Injection**: Hilt for dependency management
- **MVVM Architecture**: Clean architecture with ViewModels

## Prerequisites

- Android Studio Hedgehog or later
- Android SDK 24+ (API level 24)
- Kotlin 2.0.0+
- A Supabase project

## Setup Instructions

### 1. Create a Supabase Project

1. Go to [supabase.com](https://supabase.com) and create an account
2. Create a new project
3. Note down your project URL and anon key from the project settings

### 2. Configure Supabase in the App

1. Open `app/src/main/java/com/mob/xtravu2/data/SupabaseConfig.kt`
2. Replace the placeholder values:
   ```kotlin
   private const val SUPABASE_URL = "YOUR_SUPABASE_PROJECT_URL"
   private const val SUPABASE_ANON_KEY = "YOUR_SUPABASE_ANON_KEY"
   ```

### 3. Set up Authentication in Supabase

1. In your Supabase dashboard, go to Authentication > Settings
2. Add your app's package name to the redirect URLs:
   ```
   com.mob.xtravu2://login-callback
   ```
3. Enable email authentication in Authentication > Providers

### 4. Create Database Tables (Optional)

If you want to use custom tables, create them in your Supabase SQL editor:

```sql
-- Example user profile table
CREATE TABLE user_profiles (
  id UUID REFERENCES auth.users(id) PRIMARY KEY,
  username TEXT UNIQUE,
  full_name TEXT,
  avatar_url TEXT,
  created_at TIMESTAMP WITH TIME ZONE DEFAULT NOW(),
  updated_at TIMESTAMP WITH TIME ZONE DEFAULT NOW()
);

-- Enable Row Level Security
ALTER TABLE user_profiles ENABLE ROW LEVEL SECURITY;

-- Create policies
CREATE POLICY "Users can view own profile" ON user_profiles
  FOR SELECT USING (auth.uid() = id);

CREATE POLICY "Users can update own profile" ON user_profiles
  FOR UPDATE USING (auth.uid() = id);

CREATE POLICY "Users can insert own profile" ON user_profiles
  FOR INSERT WITH CHECK (auth.uid() = id);
```

### 5. Build and Run

1. Sync your project with Gradle files
2. Build the project
3. Run on an emulator or physical device

## Project Structure

```
app/src/main/java/com/mob/xtravu2/
├── data/
│   ├── SupabaseConfig.kt          # Supabase client configuration
│   ├── repository/
│   │   └── SupabaseRepository.kt  # Repository for all Supabase operations
│   └── model/
│       └── User.kt                # Data models
├── domain/
│   └── usecase/
│       └── AuthUseCase.kt         # Authentication business logic
├── ui/
│   ├── model/
│   │   └── AppState.kt            # UI state management
│   ├── view/
│   │   ├── ActivationScreen.kt    # Authentication screen
│   │   ├── PlayerScreen.kt        # Main app screen
│   │   ├── SettingsScreen.kt      # Settings screen
│   │   └── SplashScreen.kt        # Splash screen
│   └── viewmodel/
│       └── AppViewModel.kt        # Main ViewModel
└── MainActivity.kt                 # Main activity
```

## Key Components

### SupabaseConfig
Central configuration class that initializes the Supabase client with all necessary plugins (Auth, Postgrest, Realtime, Storage).

### SupabaseRepository
Repository class that provides a clean API for all Supabase operations:
- Authentication (sign up, sign in, sign out)
- Database operations (select, insert, update, delete)
- Real-time subscriptions
- File storage operations

### AuthUseCase
Business logic layer for authentication operations, following clean architecture principles.

### AppViewModel
Main ViewModel that manages the app's state and coordinates between the UI and business logic.

## Usage Examples

### Authentication
```kotlin
// Sign up
viewModel.signUp("user@example.com", "password123")

// Sign in
viewModel.signIn("user@example.com", "password123")

// Sign out
viewModel.signOut()
```

### Database Operations
```kotlin
// Query data
val users = supabaseRepository.select<User>("users") {
    eq("active", true)
    order("created_at", Order.DESC)
}

// Insert data
val newUser = User(email = "new@example.com", username = "newuser")
supabaseRepository.insert("users", newUser)

// Update data
supabaseRepository.update("users", updatedUser) {
    eq("id", userId)
}

// Delete data
supabaseRepository.delete("users") {
    eq("id", userId)
}
```

### Real-time Subscriptions
```kotlin
// Subscribe to table changes
supabaseRepository.subscribeToTable<User>("users", "INSERT")
    .collect { users ->
        // Handle new users
    }
```

### File Storage
```kotlin
// Upload file
val fileData = "Hello World".toByteArray()
supabaseRepository.uploadFile("avatars", "user123.jpg", fileData)

// Download file
val fileData = supabaseRepository.downloadFile("avatars", "user123.jpg")
```

## Security Considerations

1. **Row Level Security**: Enable RLS on your database tables
2. **API Keys**: Never expose your service role key in the client app
3. **User Permissions**: Use appropriate policies to restrict user access
4. **Input Validation**: Validate all user inputs before sending to the database

## Troubleshooting

### Common Issues

1. **Authentication Errors**: Check your redirect URLs and authentication settings
2. **Database Connection**: Verify your project URL and anon key
3. **Build Errors**: Ensure all dependencies are properly synced
4. **Permission Errors**: Check your RLS policies and user permissions

### Debug Mode

Enable debug logging by adding this to your SupabaseConfig:
```kotlin
install(GoTrue) {
    scheme = "com.mob.xtravu2"
    host = "login-callback"
    debug = true  // Enable debug logging
}
```

## Contributing

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Add tests if applicable
5. Submit a pull request

## License

This project is licensed under the MIT License - see the LICENSE file for details. 