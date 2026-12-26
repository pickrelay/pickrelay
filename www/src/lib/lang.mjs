// The language to mark a piece of text with: nothing when it is the language of the page around it.
// (An alert is shown the way its sender wrote it, so a page marks it when the two differ.)
export const marked = (lang, pageLang) => (lang === pageLang ? undefined : lang)
