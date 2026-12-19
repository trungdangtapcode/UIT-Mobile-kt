# Request verification and inspect the current user's state
adb shell pm verify-app-links --re-verify org.example.schedule
adb shell pm get-app-links --user cur org.example.schedule
# Resolve the URL without specifying an Activity
adb shell am start -a android.intent.action.VIEW \
  -c android.intent.category.BROWSABLE \
  -d "https://example.org/schedule/2026-11-25"
