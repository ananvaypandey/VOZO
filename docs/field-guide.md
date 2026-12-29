# VOZO field guide

Use the same build on each device. Pick distinct names and keep Bluetooth on. To rule out internet delivery, turn on airplane mode, re-enable Bluetooth, and keep Wi-Fi off. Use local files in Android’s picker.

## Two phones

1. Open **Mesh** on A and B. Confirm that both show a direct link.
2. Send ten numbered notes, a photo, a voice clip, and a small PDF. Check order, duplicates and receipts. Save the PDF and compare it to the original.
3. Leave the mesh on B. Send three more notes from A. Reopen VOZO on B and check whether they arrive once.
4. Allow notifications and microphone access. Start a call, try mute, lock the screen and check audio both ways. End the call from the notification.
5. Try calling while B is minimized and again when B is locked. Check incoming and missed call alerts. Android may require unlocking to answer.

## Three phones, one live route

Place A and C far enough apart that they cannot connect directly. Put B between them. Wait for A’s mesh map to show C at **2 hops** via B. Send a message to C, then remove B and check that the route disappears.

## Three phones, two separate encounters

This test distinguishes carrying a message from waiting for everyone to reconnect.

1. On C, copy the full VOZO ID from **Me** and share it with A. Choose **Leave mesh & close** on C.
2. On A, open **Chats → + New chat** and paste C’s ID. Keep only A and B connected. Send a unique message to C.
3. Wait for **With relay** on A. Then close A completely. Restart B to test whether its relay copy survived.
4. Open C near B. Check that C receives the message without A being present.
5. Close C, bring B back to A and reopen A. Look for **Delivered** once the receipt travels back.

## If a test fails

- Check Bluetooth, Nearby devices permission, and BLE advertising support. Android 10–11 also require location services for scans.
- Verify that the **VOZO is nearby** service is active. If Android stops it, check battery restrictions and background permissions. Force-stopping VOZO stops the mesh until you reopen it.
- For calls, check **Incoming voice calls**, sound, pop-up notifications, and Do Not Disturb. A working route is required throughout the call.
- For delayed notes, check available storage, the seven-day expiry, and whether the sender received **With relay** before leaving.

[Back to VOZO](../README.md)
