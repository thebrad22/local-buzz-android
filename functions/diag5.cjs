const path = require("path");
const os = require("os");

async function main() {
  const configstorePath = path.join(os.homedir(), ".config", "configstore", "firebase-tools.json");
  const store = require(configstorePath);
  const defaultCredentials = require("firebase-tools/lib/defaultCredentials");
  const credPath = await defaultCredentials.getCredentialPathAsync({ user: store.user, tokens: store.tokens });
  process.env.GOOGLE_APPLICATION_CREDENTIALS = credPath;

  const { GoogleAuth } = require("google-auth-library");
  const auth = new GoogleAuth({ scopes: ["https://www.googleapis.com/auth/cloud-platform"] });
  const client = await auth.getClient();
  const accessToken = (await client.getAccessToken()).token;
  const projectId = "local-buzz-48850";

  const releaseRes = await fetch(
    `https://firebaserules.googleapis.com/v1/projects/${projectId}/releases/cloud.firestore`,
    { headers: { Authorization: `Bearer ${accessToken}` } }
  );
  const release = await releaseRes.json();
  const rulesetId = release.rulesetName.split("/").pop();
  const rulesetRes = await fetch(
    `https://firebaserules.googleapis.com/v1/projects/${projectId}/rulesets/${rulesetId}`,
    { headers: { Authorization: `Bearer ${accessToken}` } }
  );
  const ruleset = await rulesetRes.json();
  const content = ruleset.source.files[0].content;
  const local = require("fs").readFileSync(path.join(__dirname, "..", "firestore.rules"), "utf8");

  console.log("Deployed content length:", content.length, "Local file length:", local.length);
  console.log("IDENTICAL:", content === local);
  if (content !== local) {
    require("fs").writeFileSync(path.join(__dirname, "deployed_rules_debug.txt"), content);
    console.log("Wrote deployed content to functions/deployed_rules_debug.txt for diffing.");
  }
}

main().catch((err) => {
  console.error("ERROR:", err.message);
  process.exit(1);
});
