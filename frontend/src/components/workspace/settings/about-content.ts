/** Product description with explicit attribution for the frozen frontend. */
import { PRODUCT_LINKS, PRODUCT_NAME } from "@/core/branding";

export const aboutMarkdown = {
  "zh-CN": `# ${PRODUCT_NAME}

${PRODUCT_NAME} 是基于 **Haifa Agent** 的智能体工作空间，提供对话、工具与技能、文件产出物及业务集成。

智能体运行由 Haifa Agent 提供；前端复用固定版本的 DeerFlow，并通过 Haifa 后端兼容其协议。

## 项目与支持

- [项目仓库](${PRODUCT_LINKS.repository})
- [问题反馈与支持](${PRODUCT_LINKS.issues})

## 第三方来源与致谢

本产品前端基于 [DeerFlow](https://github.com/bytedance/deer-flow) 的固定提交 \`e545c28ac301e6f9feae247c513d8ea8f83df294\`。
感谢 DeerFlow 作者与贡献者，以及 Next.js、React、Shadcn 和其他开源依赖的维护者。

DeerFlow 前端采用 MIT 许可证；原始版权、许可文本与补丁来源记录保留在仓库的 \`third-party/deerflow/\` 中。
内置文档和演示记录中的 DeerFlow 指上游项目，其配置说明不代表本产品的部署方式。
`,
  "en-US": `# ${PRODUCT_NAME}

${PRODUCT_NAME} is an agent workspace powered by **Haifa Agent**, with conversations, tools, skills, artifacts, and business integrations.

Haifa Agent provides the agent runtime. The frontend reuses a pinned version of DeerFlow with a compatible Haifa backend.

## Project and support

- [Project repository](${PRODUCT_LINKS.repository})
- [Issues and support](${PRODUCT_LINKS.issues})

## Third-party attribution

The frontend is based on [DeerFlow](https://github.com/bytedance/deer-flow) at commit \`e545c28ac301e6f9feae247c513d8ea8f83df294\`.
Thanks to the DeerFlow authors and contributors and the maintainers of Next.js, React, Shadcn, and the other open-source dependencies.

The DeerFlow frontend is MIT licensed. Original copyright, license text, and patch provenance are retained under \`third-party/deerflow/\` in the repository.
DeerFlow references in bundled documentation and demo records describe the upstream project; its deployment instructions do not describe this product.
`,
};
