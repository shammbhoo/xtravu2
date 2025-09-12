# Retrofit Authentication Integration

This document explains the new Retrofit-based authentication integration that has been added to the Xtravu2 app.

## Overview

The authentication system has been updated to use Retrofit for making HTTP requests to the Supabase authentication endpoint, replacing the previous Supabase client-based approach.

## What Was Added

### 1. Dependencies
- `com.squareup.retrofit2:retrofit:2.9.0`
- `com.squareup.retrofit2:converter-gson:2.9.0`
- `com.squareup.okhttp3:logging-interceptor:4.11.0`

### 2. New Files Created

#### Data Models
- `AuthRequest.kt` - Request model for authentication
- `AuthResponse.kt` - Response model from Supabase auth

#### API Service
- `AuthApiService.kt` - Retrofit interface for authentication endpoints

#### Repository
- `AuthRepository.kt` - Repository layer for authentication operations

#### Dependency Injection
- `NetworkModule.kt` - Hilt module for network dependencies

### 3. Updated Files

#### AppViewModel.kt
- Added `AuthRepository` dependency injection
- Updated `signIn()` method to use Retrofit-based authentication
- Added `testRetrofitSignIn()` method for testing

#### AppState.kt
- Added `currentUser` field to track authenticated user

## How It Works

### Authentication Flow

1. **User Input**: Email and password are collected from the UI
2. **Validation**: Input parameters are validated for null/empty values
3. **API Call**: Retrofit makes HTTP POST request to Supabase auth endpoint
4. **Response Handling**: Success/failure is handled and UI state is updated
5. **Navigation**: On success, user is navigated to the Player screen

### API Endpoint

```
POST https://qnychtapequjwndsblki.supabase.co/auth/v1/token?grant_type=password
Headers:
  - apikey: [SUPABASE_API_KEY]
  - Content-Type: application/json
Body:
  {
    "email": "user@example.com",
    "password": "userpassword"
  }
```

## Usage

### Basic Sign In

```kotlin
// In your ViewModel or UI
viewModel.signIn("user@example.com", "password123")
```

### Test with Curl Credentials

```kotlin
// Test method using the credentials from the original curl command
viewModel.testRetrofitSignIn()
```

### Check Authentication State

```kotlin
val isAuthenticated = uiState.value.isAuthenticated
val currentUser = uiState.value.currentUser
```

## Benefits

1. **Better Control**: Direct HTTP control over authentication requests
2. **Logging**: Full request/response logging for debugging
3. **Error Handling**: Comprehensive error handling and user feedback
4. **Testing**: Easy to test with mock responses
5. **Flexibility**: Can easily modify headers, add interceptors, etc.

## Error Handling

The system handles various error scenarios:
- Network errors
- Authentication failures
- Invalid credentials
- Server errors

All errors are displayed to the user through the UI state.

## Testing

To test the integration:

1. Build and run the app
2. Navigate to the authentication screen
3. Use the test credentials or your own
4. Check the logs for detailed request/response information

## Future Enhancements

- Add token refresh functionality
- Implement session management
- Add biometric authentication support
- Implement offline authentication caching
