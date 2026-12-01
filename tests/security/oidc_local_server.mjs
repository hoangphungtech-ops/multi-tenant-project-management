import { generateKeyPairSync, sign } from "node:crypto";
import { createServer } from "node:http";

const PORT = Number(process.env.OIDC_PORT || 9000);
const ISSUER = process.env.OIDC_ISSUER || `http://127.0.0.1:${PORT}`;
const KEY_ID = "mtpm-local-rsa-1";

const { publicKey, privateKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
const publicJwk = {
  ...publicKey.export({ format: "jwk" }),
  kid: KEY_ID,
  use: "sig",
  alg: "RS256",
};

function b64url(input) {
  return Buffer.from(input).toString("base64url");
}

function issueJwt(oid) {
  const now = Math.floor(Date.now() / 1000);
  const header = b64url(JSON.stringify({ alg: "RS256", typ: "JWT", kid: KEY_ID }));
  const payload = b64url(JSON.stringify({
    iss: ISSUER,
    sub: oid,
    oid,
    iat: now,
    exp: now + 3600,
  }));
  const unsigned = `${header}.${payload}`;
  const sig = sign("RSA-SHA256", Buffer.from(unsigned), privateKey).toString("base64url");
  return `${unsigned}.${sig}`;
}

const server = createServer((req, res) => {
  const url = new URL(req.url || "/", ISSUER);
  res.setHeader("Content-Type", "application/json");
  if (url.pathname === "/.well-known/openid-configuration") {
    res.end(JSON.stringify({
      issuer: ISSUER,
      jwks_uri: `${ISSUER}/jwks.json`,
      id_token_signing_alg_values_supported: ["RS256"],
    }));
    return;
  }
  if (url.pathname === "/jwks.json") {
    res.end(JSON.stringify({ keys: [publicJwk] }));
    return;
  }
  if (url.pathname === "/tokens") {
    const tokens = {
      TOKEN_A_OWNER: issueJwt("demo-owner"),
      TOKEN_A_MEMBER1: issueJwt("orga-member-1"),
      TOKEN_A_GUEST: issueJwt("orga-guest"),
      TOKEN_X: issueJwt("orga-user-x"),
      TOKEN_B_OWNER: issueJwt("orgb-owner"),
    };
    const user = url.searchParams.get("user");
    res.end(JSON.stringify(user ? { token: issueJwt(user) } : tokens));
    return;
  }
  res.statusCode = 404;
  res.end(JSON.stringify({ error: "NOT_FOUND" }));
});

server.listen(PORT, "127.0.0.1", () => {
  console.log(`[local-oidc] RS256 issuer ready at ${ISSUER}`);
});
