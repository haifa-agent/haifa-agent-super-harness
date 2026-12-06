import "katex/dist/katex.min.css";

import { getPageMap } from "nextra/page-map";
import { Layout } from "nextra-theme-docs";

import { DocsLanguageProvider } from "@/components/docs/docs-language-context";
import { buildLocalizedDocsPageMap } from "@/components/docs/docs-page-map";
import { Footer } from "@/components/landing/footer";
import { Header } from "@/components/landing/header";
import { PRODUCT_NAME } from "@/core/branding";
import { getLocaleByLang } from "@/core/i18n/locale";
import "nextra-theme-docs/style.css";

const i18n = [
  { locale: "en", name: "English" },
  { locale: "zh", name: "中文" },
];

export default async function DocLayout({ children, params }) {
  const { lang } = await params;
  const locale = getLocaleByLang(lang);
  const pages = await getPageMap(`/${lang}`);
  const pageMap = buildLocalizedDocsPageMap(`/${lang}/docs`, pages);

  return (
    <DocsLanguageProvider lang={lang}>
      <Layout
        navbar={
          <Header
            className="sticky max-w-full px-10"
            homeURL="/"
            locale={locale}
          />
        }
        pageMap={pageMap}
        docsRepositoryBase="https://github.com/bytedance/deer-flow/tree/e545c28ac301e6f9feae247c513d8ea8f83df294/frontend"
        footer={<Footer className="mt-0" />}
        i18n={i18n}
        // ... Your additional layout options
      >
        <aside className="text-muted-foreground border-b px-6 py-3 text-sm">
          {lang === "zh"
            ? `以下为冻结 DeerFlow 前端附带的上游参考文档。部署、配置与能力范围请以 ${PRODUCT_NAME} 项目 README 为准。`
            : `These are upstream reference docs bundled with the pinned DeerFlow frontend. See the ${PRODUCT_NAME} project README for deployment, configuration, and supported capabilities.`}
        </aside>
        {children}
      </Layout>
    </DocsLanguageProvider>
  );
}
