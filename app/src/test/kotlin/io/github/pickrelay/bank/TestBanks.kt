package io.github.pickrelay.bank

/**
 * Short names for the banks in the bundled list (src/main/resources/pickrelay/banks.json), for tests only. The app
 * code never names a bank itself: the list decides which banks there are.
 */
val Bank.Companion.NH: Bank get() = checkNotNull(ofCode("nh")) { "nh is not in banks.json" }
val Bank.Companion.KB: Bank get() = checkNotNull(ofCode("kb")) { "kb is not in banks.json" }
val Bank.Companion.WOORI: Bank get() = checkNotNull(ofCode("woori")) { "woori is not in banks.json" }
val Bank.Companion.IBK: Bank get() = checkNotNull(ofCode("ibk")) { "ibk is not in banks.json" }
