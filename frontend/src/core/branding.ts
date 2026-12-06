/** Product presentation only. Protocol names and persisted keys stay compatible. */
export const PRODUCT_NAME = "Haifa Agent Super Harness";
export const PRODUCT_INITIALS = "HA";
export const PRODUCT_DESCRIPTION =
  "An agent workspace powered by Haifa Agent, with conversations, tools, skills, and artifacts.";

const REPOSITORY = "haifa-agent/haifa-agent-super-harness";
export const PRODUCT_LINKS = {
  home: `https://github.com/${REPOSITORY}`,
  repository: `https://github.com/${REPOSITORY}`,
  issues: `https://github.com/${REPOSITORY}/issues`,
  support: `https://github.com/${REPOSITORY}/issues/new`,
  repositoryApi: `https://api.github.com/repos/${REPOSITORY}`,
} as const;
