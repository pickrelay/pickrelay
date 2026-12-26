// The words on the app's screens, as the pages show them inside the phones (components/screens/).
//
// They are the app's own words: every name below is a name in the screen-text tables (docs/화면-글.md), and
// test/app-texts.test.mjs fails when a text here differs from the table. Change a text in the table first.
// The English column of the table is still a proposal there, and so it is here.

export const texts = {
  en: {
    app_name: 'PickyRelay',
    main_import: 'Import settings',
    main_title: 'What do you want to send?',
    main_sub: 'Only what you choose goes to your server. Everything else stays on this phone.',
    main_recipes: 'Suggested recipes',
    main_start: 'Start with this recipe',
    main_flow: '{sample} → your server',
    common_custom: 'Custom setup',
    common_amounts: 'Reads amounts',
    common_original: 'Original text',
    common_next: 'Next',
    recipe_read_title: 'What should be read?',
    recipe_both: 'Both',
    recipe_texts_only: 'Texts only',
    recipe_apps_only: 'Apps only',
    recipe_apps_hint: 'Turn on notifications in your bank’s app first. Otherwise none will arrive.',
    recipe_banks_title: 'Which banks do you use?',
    recipe_banks_all: 'All banks',
    recipe_more: 'What gets sent',
    dest_title: 'Where should it go?',
    dest_sub: 'Only an address you enter yourself is used. Recipes can’t change it.',
    dest_address: 'Your server address',
    dest_no_server: 'No server?',
    common_secret_key: 'Secret key',
    key_optional: 'Optional',
    head_title: 'Headers',
    preview_title: 'What will be sent',
    preview_type: 'Type',
    preview_amount: 'Amount',
    preview_name: 'Name',
    preview_bank: 'Bank',
    money_in: 'Money in',
    test_send: 'Send a test',
    home_ok: 'Sending as usual',
    home_pause: 'Pause',
    home_now: 'Now',
    common_texts: 'Texts',
    common_notifications: 'App notifications',
    common_recipe: 'Recipes',
    common_destination: 'Send to',
    common_history: 'History',
    // a number or a time put into the table's sentence (`filled` below says which)
    home_last: 'Last sent 3 minutes ago.',
    home_today: 'Only **6** of today’s **48** alerts left this phone.',
    home_chart: '48 alerts today by time. The 6 sent are tall blue bars, the 42 not sent are short grey bars',
    common_senders: '3 senders',
    common_apps: '2 apps',
    home_sent_today: '6 sent today',
    saved_title: '412 saved notifications',
    home_saved_sub: 'From 23 apps, only on this phone',
    common_only_here: 'Only on this phone.',
    common_days_left: 'Deleted automatically after 7 days.',
    saved_list: '23 apps, most first',
    saved_send: 'Send',
    saved_row: '{n} · {when}',
    common_delete_all: 'Delete all',
  },
  ko: {
    app_name: '피키릴레이',
    main_import: '쓰던 설정 가져오기',
    main_title: '어떤 알림을 보낼까요?',
    main_sub: '고른 것만 내 서버로 보내요. 나머지는 이 폰에 그대로 있어요.',
    main_recipes: '추천 레시피',
    main_start: '이 레시피로 시작',
    main_flow: '{sample} → 내 서버',
    common_custom: '직접 고르기',
    common_amounts: '금액까지 정리',
    common_original: '받은 글 그대로',
    common_next: '다음',
    recipe_read_title: '무엇을 읽을까요?',
    recipe_both: '둘 다',
    recipe_texts_only: '문자만',
    recipe_apps_only: '앱 알림만',
    recipe_apps_hint: '앱 알림은 은행 앱에서 먼저 켜 두어야 와요.',
    recipe_banks_title: '어느 은행을 쓰세요?',
    recipe_banks_all: '모든 은행',
    recipe_more: '보내는 내용 더 보기',
    dest_title: '어디로 보낼까요?',
    dest_sub: '주소는 직접 넣은 것만 써요. 레시피가 주소를 바꿀 수 없어요.',
    dest_address: '내 서버 주소',
    dest_no_server: '서버가 없나요?',
    common_secret_key: '비밀 열쇠',
    key_optional: '없어도 돼요',
    head_title: '함께 보낼 값(헤더)',
    preview_title: '이렇게 나가요',
    preview_type: '종류',
    preview_amount: '금액',
    preview_name: '상대',
    preview_bank: '은행',
    money_in: '입금',
    test_send: '시험 보내기',
    home_ok: '잘 보내고 있어요',
    home_pause: '잠시 멈추기',
    home_now: '지금',
    common_texts: '문자',
    common_notifications: '앱 알림',
    common_recipe: '레시피',
    common_destination: '보낼 곳',
    common_history: '보낸 기록',
    home_last: '마지막으로 3분 전에 보냈어요.',
    home_today: '오늘 온 **48건** 가운데 **6건**만 나갔어요.',
    home_chart: '오늘 온 알림 48건의 시각. 보낸 6건은 파란 긴 줄, 보내지 않은 42건은 회색 짧은 줄',
    common_senders: '번호 3개',
    common_apps: '앱 2개',
    home_sent_today: '오늘 6건 보냈어요',
    saved_title: '모은 알림 412건',
    home_saved_sub: '앱 23개, 이 폰에만 있어요',
    common_only_here: '이 폰에만 있어요.',
    common_days_left: '7일이 지나면 저절로 지워져요.',
    saved_list: '앱 23개, 많이 온 순서',
    saved_send: '보내기',
    saved_row: '{n}건 · {when}',
    common_delete_all: '모두 지우기',
  },
}

// What was put into the sentences above. The numbers are the sample day of the home screen (lib/day.mjs) and the
// sample list of saved notifications (screen 8).
export const filled = {
  home_last: { when: { en: '3 minutes ago', ko: '3분 전' } },
  home_today: { n: 48, sent: 6 },
  home_chart: { n: 48, sent: 6, kept: 42 },
  common_senders: { n: 3 },
  common_apps: { n: 2 },
  home_sent_today: { n: 6 },
  saved_title: { n: 412 },
  home_saved_sub: { n: 23 },
  saved_list: { n: 23 },
  common_days_left: { n: 7, days: 7 },
}

// Sentences the pages fill in themselves, once for each thing they show: the sample alert on the line that leaves
// (components/Flow.astro) and a row of the saved list (components/screens/SavedScreen.astro).
export const filledByPage = { main_flow: ['sample'], saved_row: ['n', 'when'] }

// What Android itself writes in the phone's language: the hours under the chart. The app's home screen leaves noon
// out when it would touch 'Now' (HomeAxis in ui/screens/HomeParts.kt); that happens with the longer English hours.
// (The name of the country and 'three minutes ago' are Android's too: they are with the country, src/countries/.)
export const fromAndroid = {
  en: { midnight: '12 AM', noon: '12 PM', noonOnHome: false },
  ko: { midnight: '0시', noon: '12시', noonOnHome: true },
}

// The address in the app's sample screens (app/…/fake/Samples.kt). The sample alerts are not here: they differ from
// country to country (src/countries/).
export const address = { url: 'https://example.com/hook', host: 'example.com' }

// A sentence of the table marks strong words with **…**. This gives it back as HTML: the strong word that is the
// number of sent alerts is blue, as in the app.
export function strong(sentence, sent) {
  const isSent = new RegExp(`^${sent}(\\D|$)`)
  return sentence
    .split('**')
    .map((part, index) => (index % 2 === 0 ? part : `<b${isSent.test(part) ? ' class="sent"' : ''}>${part}</b>`))
    .join('')
}
