package com.nsa.notes.auth

/**
 * Firebase project settings, copied from the v1 app's google-services.json.
 * The API key is a public client identifier (not a secret); it only selects the project.
 */
object FirebaseConfig {
    const val API_KEY = "AIzaSyCJ3rVbV-d-ZBFAk5ZjdKTwHgAkRpxNTLs"
    const val DATABASE_URL = "https://shiksha-aid-default-rtdb.firebaseio.com"

    /** OAuth *web* client id (type 3) of the project; v1 used the same one for Google Sign-In. */
    const val GOOGLE_WEB_CLIENT_ID = "1018363210699-7s10u1k3sre59p70gdhbrip2dog2lv1p.apps.googleusercontent.com"

    /** v1's Realtime Database layout: NotesApp/data/<uid>/<timeStamp> and NotesApp/users/<uid>. */
    const val LEGACY_ROOT = "NotesApp"
}
