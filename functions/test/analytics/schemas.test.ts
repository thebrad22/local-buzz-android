import {
  AnalyticsEventSchema,
  AnalyticsEventNameSchema,
  isSensitiveParamKey,
  ANALYTICS_EVENT_NAMES,
  ALLOWED_ANALYTICS_PARAM_KEYS,
} from "../../src/contracts/analytics/schemas";

describe("AnalyticsEventNameSchema", () => {
  it("accepts every documented event name", () => {
    for (const name of ANALYTICS_EVENT_NAMES) {
      expect(AnalyticsEventNameSchema.safeParse(name).success).toBe(true);
    }
  });

  it("rejects an event name not on the allowlist", () => {
    expect(AnalyticsEventNameSchema.safeParse("user_deleted_everything").success).toBe(false);
  });
});

describe("isSensitiveParamKey", () => {
  it.each(["email", "userEmail", "phone", "phoneNumber", "address", "dob", "birthDate", "gender", "fullName", "lat", "lng", "longitude", "authToken", "couponCode", "paymentMethod", "cardNumber", "password", "ssn"])(
    "flags %s as sensitive",
    (key) => {
      expect(isSensitiveParamKey(key)).toBe(true);
    },
  );

  it.each(["entityType", "category", "distanceBucket", "sponsored", "isPro", "resultCount"])(
    "does not flag the safe key %s as sensitive",
    (key) => {
      expect(isSensitiveParamKey(key)).toBe(false);
    },
  );
});

describe("AnalyticsEventSchema", () => {
  it("accepts an event with no params", () => {
    expect(AnalyticsEventSchema.safeParse({ name: "onboarding_completed" }).success).toBe(true);
  });

  it("accepts an event with only allowlisted params", () => {
    const result = AnalyticsEventSchema.safeParse({
      name: "feed_item_viewed",
      params: { entityType: "event", category: "music", distanceBucket: "1-5mi", sponsored: false },
    });
    expect(result.success).toBe(true);
  });

  it("rejects a param key not on the allowlist", () => {
    const result = AnalyticsEventSchema.safeParse({
      name: "feed_item_viewed",
      params: { someUnlistedKey: "value" },
    });
    expect(result.success).toBe(false);
  });

  it("rejects a sensitive-looking param key even if it were hypothetically allowlisted", () => {
    // exact-address / email / dob / gender / name / phone / payment / coupon
    // codes must never be attachable, per ANALYTICS_AND_CONFIG.md.
    for (const sensitiveKey of ["email", "exactAddress", "dob", "gender", "name", "phone", "paymentToken", "couponCode"]) {
      const result = AnalyticsEventSchema.safeParse({ name: "purchase_outcome", params: { [sensitiveKey]: "x" } });
      expect(result.success).toBe(false);
    }
  });

  it("rejects an unknown event name entirely, independent of params", () => {
    expect(AnalyticsEventSchema.safeParse({ name: "not_a_real_event", params: {} }).success).toBe(false);
  });

  it("every allowed param key is itself never flagged as sensitive (no accidental self-contradiction)", () => {
    for (const key of ALLOWED_ANALYTICS_PARAM_KEYS) {
      expect(isSensitiveParamKey(key)).toBe(false);
    }
  });
});
