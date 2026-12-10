package com.nsa.notes.auth

/**
 * Firebase project settings, copied from the v1 app's google-services.json.
 * The API key is a public client identifier (not a secret); it only selects the project.
 */
object FirebaseConfig {
    const val API_KEY = "AIzaSyCJ3rVbV-d-ZBFAk5ZjdKTwHgAkRpxNTLs"
    const val DATABASE_URL = "https://shiksha-aid-default-rtdb.firebaseio.com"

    /** OAuth *web* client id (type 3) of the project; v1 used the same one for Google Sign-In. */
    const val GOOGLE_WEB_CLIENT_ID = "1018363210699-vcgp8ophisr9hjfn1qmv8meqqv9q478o.apps.googleusercontent.com"

    /** v1's Realtime Database layout: NotesApp/data/<uid>/<timeStamp> and NotesApp/users/<uid>. */
    const val LEGACY_ROOT = "NotesApp"
}
