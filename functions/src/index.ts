import * as admin from "firebase-admin";
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";

admin.initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-zappmess-d50468ee-2b85-4698-8159-72c3bd0e4c95";

function getDb() {
  return admin.firestore().databaseId === DATABASE_ID
    ? admin.firestore()
    : admin.firestore(admin.app(), DATABASE_ID);
}

/**
 * Dispatches FCM push notifications to chat participants when a new message is created.
 */
export const onMessageCreated = onDocumentCreated(
  {
    document: "chats/{chatId}/messages/{messageId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const data = event.data?.data();
    if (!data) return;

    const senderId: string = data.senderId || "";
    const senderName: string = data.senderName || "ZAPP User";
    const participants: string[] = Array.isArray(data.participantUids)
      ? data.participantUids
      : [];
    const recipients = participants.filter((uid) => uid !== senderId);
    if (recipients.length === 0) return;

    const db = getDb();
    const tokensSnap = await db
      .collection("deviceTokens")
      .where("userId", "in", recipients.slice(0, 30))
      .get();

    const tokens = tokensSnap.docs
      .map((doc) => doc.get("token") as string | undefined)
      .filter((t): t is string => Boolean(t));

    if (tokens.length === 0) return;

    const body =
      data.messageType === "text"
        ? String(data.text || "New message").slice(0, 140)
        : `Sent a ${data.messageType || "media"} message`;

    await admin.messaging().sendEachForMulticast({
      tokens,
      notification: {
        title: senderName,
        body,
      },
      data: {
        chatId: event.params.chatId,
        type: "message",
      },
      android: {
        priority: "high",
        notification: {
          channelId: "zapp_messages",
        },
      },
    });
  }
);

/**
 * Dispatches high-priority FCM call alerts on incoming calls.
 */
export const onCallCreated = onDocumentCreated(
  {
    document: "calls/{callId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const data = event.data?.data();
    if (!data || data.status !== "ringing") return;

    const calleeId: string = data.calleeId || "";
    if (!calleeId) return;

    const db = getDb();
    const tokensSnap = await db
      .collection("deviceTokens")
      .where("userId", "==", calleeId)
      .get();

    const tokens = tokensSnap.docs
      .map((doc) => doc.get("token") as string | undefined)
      .filter((t): t is string => Boolean(t));

    if (tokens.length === 0) return;

    await admin.messaging().sendEachForMulticast({
      tokens,
      notification: {
        title: `Incoming ${data.callType || "voice"} call`,
        body: `${data.callerName || "Someone"} is calling you on ZAPP`,
      },
      data: {
        callId: event.params.callId,
        type: "call",
      },
      android: {
        priority: "high",
        notification: {
          channelId: "zapp_calls",
        },
      },
    });
  }
);

/**
 * Cleans up expired 24-hour status updates every hour.
 */
export const cleanupExpiredStatuses = onSchedule("every 60 minutes", async () => {
  const db = getDb();
  const now = admin.firestore.Timestamp.now();
  const expiredSnap = await db
    .collection("statuses")
    .where("expiresAt", "<=", now)
    .limit(200)
    .get();

  if (expiredSnap.empty) return;

  const batch = db.batch();
  expiredSnap.docs.forEach((doc) => batch.delete(doc.ref));
  await batch.commit();
});
