# 📱 MindGallery - Photo & Note Management App

An intelligent Android application for managing photos and notes with a Notion-style rich-text editor, allowing inline media insertion, collections organization, and real-time search.

## ✨ Features

- **Notion-style Rich Text Editor** - Insert images/videos inline at cursor position with formatting support (bold, italic, underline, strikethrough)
- **Masonry Photo Gallery** - Browse device media with dynamic heights based on aspect ratio and smooth 60fps scrolling
- **Smart Collections** - Organize notes into collections with auto-updating covers and real-time count synchronization
- **Real-time Search** - Search notes instantly with 300ms debounce and filter chips (All/Favorites)
- **Multi-user Authentication** - Secure login/signup with password hashing and avatar customization
- **Autosave** - Automatic note saving with 800ms debounce and status indicator

## 🛠️ Tech Stack

### Core
- **Language:** Kotlin
- **Architecture:** MVVM with Repository Pattern
- **Async:** Coroutines & Flow for reactive data streams
- **UI:** Material Design 3, ViewBinding

### Database & Storage
- **Room Database** - SQLite ORM with Flow queries and migrations
- **DataStore** - Preferences storage for user session
- **MediaStore API** - Device media access

### Media & UI
- **Coil** - Image loading and caching
- **ExoPlayer (Media3)** - Video playback
- **RecyclerView** - Custom adapters with StaggeredGridLayoutManager

### Libraries
```gradle
- Room: 2.8.2
- Coroutines: 1.10.2
- Lifecycle: 2.9.4
- Material: 1.13.0
- Coil: 2.7.0
- ExoPlayer: 1.8.0
- DataStore: 1.0.0
```

## 🏗️ Architecture

```
┌─────────────────────────────────────────┐
│     UI Layer (Activities/Fragments)     │
│  - MainActivity (Bottom Navigation)     │
│  - PhotosFragment, NotesFragment        │
│  - NoteEditorActivity                   │
└──────────────┬──────────────────────────┘
               │
┌──────────────▼──────────────────────────┐
│          ViewModel Layer                 │
│  - PhotosViewModel, AlbumsViewModel      │
└──────────────┬──────────────────────────┘
               │
┌──────────────▼──────────────────────────┐
│        Repository Layer                  │
│  - UserRepository, AuthRepository        │
│  - FavoritesRepository                   │
└──────────────┬──────────────────────────┘
               │
┌──────────────▼──────────────────────────┐
│          Data Layer                      │
│  - Room Database (4 entities)            │
│  - DataStore, MediaStore API             │
└─────────────────────────────────────────┘
```

## 📦 Database Schema

**Entities:**
- `Note` - Notes with title, content, tags, coverUri
- `NoteMedia` - Join table (note ↔ media)
- `Collection` - Collections with name and cover
- `CollectionMedia` - Join table (collection ↔ note)

**Optimizations:**
- Indexes on `coverUri` and `(collectionId, noteId)`
- JOIN queries for efficient data retrieval
- Flow-based reactive updates

## 🚀 Setup & Run

### Prerequisites
- Android Studio Hedgehog | 2023.1.1 or later
- JDK 17
- Android SDK 24+ (minSdk: 24, targetSdk: 36)

### Installation

1. **Clone the repository**
   ```bash
   git clone https://github.com/TuanNgoNo1/MindGallery.git
   cd MindGallery
   ```

2. **Open in Android Studio**
   - Open Android Studio
   - Select "Open an Existing Project"
   - Navigate to the cloned directory

3. **Sync Gradle**
   - Android Studio will automatically sync Gradle
   - Wait for dependencies to download

4. **Run the app**
   - Connect an Android device or start an emulator
   - Click "Run" (Shift + F10) or the green play button
   - Grant required permissions (READ_MEDIA_IMAGES, READ_MEDIA_VIDEO)

### Permissions Required
```xml
<uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
<uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" 
                 android:maxSdkVersion="32" />
```

## 📸 Screenshots

| Photos Tab | Notes Tab | Note Editor |
|------------|-----------|-------------|
| Masonry layout with media | Grid with search | Rich-text editor |

| Collections | Profile |
|-------------|---------|
| Organized albums | User management |

## 🎯 Key Technical Achievements

### Performance Optimization
- Reduced database query time from **O(n) to O(1)** using indexes
- Implemented item width caching for smooth scrolling
- Item prefetch enabled for 60fps performance

### Custom Views
- **ContentEditorView** - Custom LinearLayout with dynamic EditText creation
- Inline media insertion at cursor position
- HTML persistence to preserve formatting

### Memory Management
- Fixed memory leaks from ViewTreeObserver and coroutines
- Proper lifecycle management with lifecycleScope
- Efficient resource cleanup

### Database Migrations
- 3 successful migrations (version 1→4)
- Backward compatibility maintained
- Schema optimization with indexes

## 📱 App Structure

```
com.example.mindgallery/
├── data/
│   ├── auth/              # Authentication & User Management
│   ├── collections/       # Collections Management
│   ├── favorites/         # Favorites Repository
│   ├── media/             # MediaStore DataSource
│   └── notes/             # Notes, Database, DAOs
├── domain/
│   └── model/             # Domain Models
├── ui/
│   ├── albums/            # Collections UI
│   ├── favorites/         # Favorites UI
│   ├── notes/             # Notes & Editor UI
│   ├── photos/            # Photo Gallery UI
│   └── profile/           # Profile & Auth UI
├── viewer/                # Full-screen Media Viewer
├── MainActivity.kt        # Bottom Navigation
└── SplashActivity.kt      # Splash Screen
```

## 🔮 Future Enhancements

- [ ] Cloud sync with Firebase/Supabase
- [ ] Export notes to PDF/Markdown
- [ ] AI-powered image tagging
- [ ] Cross-platform support (iOS, Web)
- [ ] Offline mode with sync
- [ ] Full-text search in note content
- [ ] Sharing notes/collections

## 📄 License

This project is open source and available under the [MIT License](LICENSE).

## 👤 Author

**Tuan Ngo**
- GitHub: [@TuanNgoNo1](https://github.com/TuanNgoNo1)

## 🙏 Acknowledgments

- Material Design 3 guidelines
- Android Jetpack libraries
- Kotlin Coroutines documentation

---

**⭐ If you find this project useful, please consider giving it a star!**
