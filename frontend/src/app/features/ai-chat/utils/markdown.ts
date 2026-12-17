import { Marked } from 'marked';

const escapeHtml = (text: string): string =>
  text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');

/**
 * Markdown des réponses du modèle. Le HTML brut est neutralisé, et ni image ni lien n'est produit :
 * une réponse ne doit pas pouvoir faire sortir de données vers une adresse externe.
 * Angular assainit ensuite le résultat lié à `innerHTML`.
 */
const parser = new Marked({ gfm: true, breaks: true });
parser.use({
  renderer: {
    html: ({ text }) => escapeHtml(text),
    image: ({ text }) => escapeHtml(text),
    link({ tokens }) {
      return this.parser.parseInline(tokens);
    },
  },
});

export function renderMarkdown(content: string): string {
  return parser.parse(content ?? '', { async: false });
}
