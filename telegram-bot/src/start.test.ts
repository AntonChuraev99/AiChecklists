import { describe, expect, it } from "vitest";
import { InternalApiError } from "./backend";
import { parseCommand } from "./draft";
import { LANGS, t } from "./i18n";
import { linkThenPremium, parseStartArg, type PremiumLinkDeps } from "./start";

/** 43 base64url chars, like Python's `secrets.token_urlsafe(32)`. */
const TOKEN = "Ab3_-".repeat(8) + "xYz";

describe("parseStartArg", () => {
  it("reads the four deep links", () => {
    expect(parseStartArg("")).toEqual({ kind: "welcome" });
    expect(parseStartArg("premium")).toEqual({ kind: "premium" });
    expect(parseStartArg(TOKEN)).toEqual({ kind: "link", token: TOKEN });
    expect(parseStartArg(`premium_${TOKEN}`)).toEqual({ kind: "premium_link", token: TOKEN });
  });

  it("survives the command parser and fits Telegram's 64-char start parameter", () => {
    const arg = `premium_${TOKEN}`;
    expect(arg.length).toBe(51);
    expect(parseStartArg(parseCommand(`/start ${arg}`).arg)).toEqual({ kind: "premium_link", token: TOKEN });
  });

  it("keeps a plain token that happens to start with premium_ a token", () => {
    const token = "premium_" + TOKEN.slice(8);
    expect(token.length).toBe(43);
    expect(parseStartArg(token)).toEqual({ kind: "link", token });
  });

  it("refuses anything that is not a token", () => {
    for (const bad of ["short", "Premium", "premium ", "premium_", `${TOKEN}!`, "a".repeat(65)]) {
      expect(parseStartArg(bad), bad).toEqual({ kind: "invalid" });
    }
  });
});

const s = t("en");
const refused = (status: number, code: string) => new InternalApiError(status, code, "consume_app_token");
const down = () => new InternalApiError(503, "unavailable", "premium_status");

/** A chat whose visible steps land in `log`; `fail` makes the next call of a step throw. */
class Chat {
  readonly log: string[] = [];
  readonly fail: { consume?: Error; getLink?: Error; send?: Error; premium?: Error } = {};
  used = false;
  linked = false;
  /** The account this Telegram is linked to now. */
  googleUid = "g1";
  private readonly data = new Map<string, unknown>();

  private trip(step: keyof Chat["fail"]): void {
    const e = this.fail[step];
    delete this.fail[step];
    if (e) throw e;
  }

  readonly deps: PremiumLinkDeps = {
    store: {
      get: async <T>(k: string) => this.data.get(k) as T | undefined,
      put: async <T>(k: string, v: T) => void this.data.set(k, v),
    },
    consume: async () => {
      this.trip("consume");
      if (this.used) throw refused(410, "token_used");
      this.used = this.linked = true;
      return { google_uid: "g1", credit_user_id: "c1" };
    },
    getLink: async () => {
      this.trip("getLink");
      return this.linked ? { googleUid: this.googleUid, creditUserId: "c1" } : null;
    },
    send: async (text) => {
      this.trip("send");
      this.log.push(text);
    },
    showPremium: async () => {
      this.trip("premium");
      this.log.push("PREMIUM");
    },
    offerChannel: async (uid) => void this.log.push(`OFFER ${uid}`),
    trackLinked: async (id) => void this.log.push(`EVENT ${id}`),
  };

  run(updateId: number, attempt = 1): Promise<void> {
    return linkThenPremium(this.deps, s, TOKEN, updateId, attempt);
  }
}

const FULL = [s.linked, "EVENT c1", "PREMIUM", "OFFER g1"];

describe("linkThenPremium", () => {
  it("connects, shows the subscription, and only then offers the reminder channel", async () => {
    const chat = new Chat();
    await chat.run(1);
    expect(chat.log).toEqual(FULL);
    expect(chat.log[0]).not.toContain("/lists"); // no long help before the invoice
  });

  it("a replay after a failed subscription screen repeats neither «connected» nor the event", async () => {
    const chat = new Chat();
    chat.fail.premium = down();
    await expect(chat.run(1)).rejects.toThrow("premium_status");
    chat.fail.premium = down();
    await expect(chat.run(1, 2)).rejects.toThrow("premium_status");
    await chat.run(1, 3);
    expect(chat.log).toEqual(FULL);
  });

  it("a replay after «connected» itself failed to send says it once", async () => {
    const chat = new Chat();
    chat.fail.send = new Error("telegram down");
    await expect(chat.run(1)).rejects.toThrow("telegram down");
    await chat.run(1, 2);
    expect(chat.log).toEqual(FULL);
  });

  it("a second tap on the same link just shows the subscription, also when that is replayed", async () => {
    const chat = new Chat();
    await chat.run(1);
    chat.log.length = 0;
    await chat.run(2);
    expect(chat.log).toEqual(["PREMIUM"]);

    chat.fail.premium = down();
    await expect(chat.run(3)).rejects.toThrow("premium_status");
    await chat.run(3, 2);
    expect(chat.log).toEqual(["PREMIUM", "PREMIUM"]);
  });

  it("a second tap that fails on the account check and is replayed announces nothing", async () => {
    for (const step of ["consume", "getLink"] as const) {
      const chat = new Chat();
      await chat.run(1);
      chat.log.length = 0;
      chat.fail[step] = down();
      await expect(chat.run(2)).rejects.toThrow("premium_status");
      await chat.run(2, 2);
      expect(chat.log, step).toEqual(["PREMIUM"]);
    }
  });

  it("a token another Telegram spent never sells to the account linked here", async () => {
    const chat = new Chat();
    chat.used = chat.linked = true;
    chat.googleUid = "gX";
    await chat.run(1);
    expect(chat.log).toEqual([s.premiumLinkExpired]);
  });

  it("a second tap after this Telegram moved to another account is refused", async () => {
    const chat = new Chat();
    await chat.run(1);
    chat.log.length = 0;
    chat.googleUid = "gX";
    await chat.run(2);
    expect(chat.log).toEqual([s.premiumLinkExpired]);
  });

  it("a token used by another Telegram account is refused here", async () => {
    const chat = new Chat();
    chat.used = true;
    await chat.run(1);
    expect(chat.log).toEqual([s.premiumLinkExpired]);
  });

  it("an expired or unknown token never sells to the account linked earlier", async () => {
    for (const e of [refused(410, "token_expired"), refused(404, "unknown_token")]) {
      const chat = new Chat();
      chat.linked = true;
      chat.fail.consume = e;
      await chat.run(1);
      expect(chat.log).toEqual([s.premiumLinkExpired]);
    }
  });

  it("explains a missing account and lets the queue retry an outage", async () => {
    const chat = new Chat();
    chat.fail.consume = refused(409, "no_account");
    await chat.run(1);
    expect(chat.log).toEqual([s.noAccount]);

    chat.log.length = 0;
    chat.fail.consume = refused(503, "unavailable");
    await expect(chat.run(2)).rejects.toThrow("unavailable");
    expect(chat.log).toEqual([]);
  });

  it("the expired-link text points to /premium in every language", () => {
    for (const lang of LANGS) expect(t(lang).premiumLinkExpired).toContain("/premium");
  });
});
