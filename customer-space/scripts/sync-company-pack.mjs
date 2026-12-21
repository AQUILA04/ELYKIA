import { cpSync, existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const customerRoot = join(here, '..');
const repoRoot = join(customerRoot, '..');
const slug = (process.env.COMPANY_SLUG || 'amenouveve-yaveh').trim();
const dest = join(customerRoot, 'src', 'assets', 'company-pack');

rmSync(dest, { recursive: true, force: true });
mkdirSync(dest, { recursive: true });

const emptyManifest = {
  slug: slug || null,
  supportHours: null,
  heroSlides: [],
  marketingCards: [],
};

if (!slug) {
  writeFileSync(join(dest, 'manifest.json'), JSON.stringify(emptyManifest, null, 2));
  process.exit(0);
}

const packDir = join(repoRoot, 'deploy', 'companies', slug);
const jsonPath = join(packDir, 'company.json');
if (!existsSync(jsonPath)) {
  writeFileSync(join(dest, 'manifest.json'), JSON.stringify(emptyManifest, null, 2));
  process.exit(0);
}

const pack = JSON.parse(readFileSync(jsonPath, 'utf8'));
const space = pack.customerSpace || {};
const assetsDir = join(packDir, 'customer-space');
if (existsSync(assetsDir)) {
  cpSync(assetsDir, dest, { recursive: true });
}

const prefix = 'assets/company-pack/';
const mapImage = (image) => (image ? prefix + image.replace(/^\/+/, '') : null);

writeFileSync(
  join(dest, 'manifest.json'),
  JSON.stringify(
    {
      slug,
      supportHours: space.supportHours || null,
      heroSlides: (space.heroSlides || []).map((slide) => ({
        title: slide.title,
        text: slide.text,
        image: mapImage(slide.image),
      })),
      marketingCards: (space.marketingCards || []).map((card) => ({
        title: card.title,
        subtitle: card.subtitle,
        image: mapImage(card.image),
      })),
    },
    null,
    2,
  ),
);
