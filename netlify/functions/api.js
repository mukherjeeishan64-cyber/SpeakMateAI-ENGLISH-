/**
 * Temporary diagnostic webhook receiver for FamGateway on Netlify.
 * - Logs incoming POST event.body to Netlify function logs
 * - Always returns HTTP 200 with { "success": true }
 * - No password, auth, or signature checks
 *
 * NOTE: Does NOT write to Firestore or activate Premium subscriptions.
 * After confirming webhook delivery, restore the verified backend from
 * netlify/payment-api.backup.js.
 */
export const handler = async (event) => {
  const method = String(event?.httpMethod || "").toUpperCase();

  if (method === "POST") {
    const bodyText = event?.isBase64Encoded
      ? Buffer.from(event?.body || "", "base64").toString("utf8")
      : (event?.body ?? "");
    console.log(bodyText);
  }

  return {
    statusCode: 200,
    headers: {
      "Content-Type": "application/json; charset=utf-8"
    },
    body: JSON.stringify({ success: true })
  };
};
