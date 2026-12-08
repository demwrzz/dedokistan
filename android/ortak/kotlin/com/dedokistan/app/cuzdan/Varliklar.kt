package com.dedokistan.app.cuzdan

private const val CG = "https://assets.coingecko.com/"

/** Ağ türü: imzalama ve adres biçimi buna göre değişir. */
enum class Tur { UTXO, EVM, SOLANA }

/**
 * Cüzdanın desteklediği ağlar. EVM ağlarının hepsi aynı adresi kullanır (m/44'/60'/0'/0/0).
 * Yollar Trust Wallet / Exodus / Phantom ile aynı: aynı 12 kelime orada da aynı adresleri verir.
 */
enum class Zincir(
    val ad: String,
    val chainId: Long,
    val rpc: List<String>,
    val gezgin: String,          // işlem/adres bağlantıları için
    val gecmisApi: String?,      // Blockscout v2 (yoksa geçmiş gezginde açılır)
    val logo: String,
    val renk: Long,
    val tur: Tur = Tur.EVM,
) {
    BTC("Bitcoin", 0, emptyList(), "https://mempool.space", null,
        CG + "coins/images/1/large/bitcoin.png", 0xFFF7931A, Tur.UTXO),
    LTC("Litecoin", 0, emptyList(), "https://litecoinspace.org", null,
        CG + "coins/images/2/large/litecoin.png", 0xFF345D9D, Tur.UTXO),
    DOGE("Dogecoin", 0, emptyList(), "https://blockchair.com/dogecoin", null,
        CG + "coins/images/5/large/dogecoin.png", 0xFFC2A633, Tur.UTXO),
    SOL("Solana", 0, listOf("https://solana-rpc.publicnode.com", "https://api.mainnet-beta.solana.com"), "https://solscan.io", null,
        CG + "coins/images/4128/large/solana.png", 0xFF9945FF, Tur.SOLANA),
    ETH("Ethereum", 1, listOf("https://ethereum-rpc.publicnode.com", "https://eth.llamarpc.com", "https://rpc.ankr.com/eth"),
        "https://etherscan.io", "https://eth.blockscout.com",
        CG + "asset_platforms/images/279/large/ethereum.png", 0xFF627EEA),
    BSC("BNB Smart Chain", 56, listOf("https://bsc-rpc.publicnode.com", "https://bsc-dataseed.bnbchain.org", "https://rpc.ankr.com/bsc"),
        "https://bscscan.com", null,
        CG + "asset_platforms/images/1/large/bnb_smart_chain.png", 0xFFF3BA2F),
    POLYGON("Polygon", 137, listOf("https://polygon-bor-rpc.publicnode.com", "https://polygon-rpc.com", "https://rpc.ankr.com/polygon"),
        "https://polygonscan.com", "https://polygon.blockscout.com",
        CG + "asset_platforms/images/15/large/polygon_pos.png", 0xFF8247E5),
    BASE("Base", 8453, listOf("https://base-rpc.publicnode.com", "https://mainnet.base.org", "https://rpc.ankr.com/base"),
        "https://basescan.org", "https://base.blockscout.com",
        CG + "asset_platforms/images/131/large/base.png", 0xFF0052FF),
    ARBITRUM("Arbitrum One", 42161, listOf("https://arbitrum-one-rpc.publicnode.com", "https://arb1.arbitrum.io/rpc", "https://rpc.ankr.com/arbitrum"),
        "https://arbiscan.io", "https://arbitrum.blockscout.com",
        CG + "asset_platforms/images/33/large/AO_logomark.png", 0xFF28A0F0),
    OPTIMISM("Optimism", 10, listOf("https://optimism-rpc.publicnode.com", "https://mainnet.optimism.io"),
        "https://optimistic.etherscan.io", "https://explorer.optimism.io",
        CG + "coins/images/25244/large/Optimism.png", 0xFFFF0420),
    AVAX("Avalanche C-Chain", 43114, listOf("https://avalanche-c-chain-rpc.publicnode.com", "https://api.avax.network/ext/bc/C/rpc"),
        "https://snowtrace.io", null,
        CG + "coins/images/12559/large/Avalanche_Circle_RedWhite_Trans.png", 0xFFE84142);

    val evm: Boolean get() = tur == Tur.EVM
    /** Ethereum'un L2'leri (OP-Stack): ayrıca küçük bir L1 veri ücreti öder. */
    val opStack: Boolean get() = this == BASE || this == OPTIMISM

    fun islemLinki(hash: String) = when (this) {
        DOGE -> "$gezgin/transaction/$hash"
        else -> "$gezgin/tx/$hash"
    }
    fun adresLinki(adres: String) = when (this) {
        SOL -> "$gezgin/account/$adres"
        else -> "$gezgin/address/$adres"
    }
}

/** Cüzdanda gösterilen bir coin/token. sozlesme == null ise ağın kendi parası (BTC, ETH, BNB…). */
data class Varlik(
    val id: String,
    val ad: String,
    val sembol: String,
    val zincir: Zincir,
    val ondalik: Int,
    val sozlesme: String? = null,
    val cgId: String? = null,     // CoinGecko fiyat kimliği
    val logo: String = "",
    val ozel: Boolean = false,    // kullanıcının eklediği token
) {
    val yerel: Boolean get() = sozlesme == null
    /** Ağın kendi parası (ücretler bununla ödenir). */
    val ucretSembol: String get() = VARSAYILAN_VARLIKLAR.first { it.zincir == zincir && it.yerel }.sembol
}

private val LOGO_BTC = CG + "coins/images/1/large/bitcoin.png"
private val LOGO_ETH = CG + "coins/images/279/large/ethereum.png"
private val LOGO_BNB = CG + "coins/images/825/large/bnb-icon2_2x.png"
private val LOGO_POL = CG + "coins/images/32440/large/pol.png"
private val LOGO_USDT = CG + "coins/images/325/large/Tether.png"
private val LOGO_USDC = CG + "coins/images/6319/large/USDC.png"
private val LOGO_LTC = CG + "coins/images/2/large/litecoin.png"
private val LOGO_DOGE = CG + "coins/images/5/large/dogecoin.png"
private val LOGO_SOL = CG + "coins/images/4128/large/solana.png"
private val LOGO_AVAX = CG + "coins/images/12559/large/Avalanche_Circle_RedWhite_Trans.png"

/** Sözleşme adresleri ve ondalıklar zincir üzerinden doğrulandı. */
val VARSAYILAN_VARLIKLAR = listOf(
    Varlik("btc", "Bitcoin", "BTC", Zincir.BTC, 8, null, "bitcoin", LOGO_BTC),
    Varlik("eth", "Ethereum", "ETH", Zincir.ETH, 18, null, "ethereum", LOGO_ETH),
    Varlik("sol", "Solana", "SOL", Zincir.SOL, 9, null, "solana", LOGO_SOL),
    Varlik("ltc", "Litecoin", "LTC", Zincir.LTC, 8, null, "litecoin", LOGO_LTC),
    Varlik("doge", "Dogecoin", "DOGE", Zincir.DOGE, 8, null, "dogecoin", LOGO_DOGE),
    Varlik("avax", "Avalanche", "AVAX", Zincir.AVAX, 18, null, "avalanche-2", LOGO_AVAX),
    Varlik("bnb", "BNB", "BNB", Zincir.BSC, 18, null, "binancecoin", LOGO_BNB),
    Varlik("pol", "Polygon", "POL", Zincir.POLYGON, 18, null, "polygon-ecosystem-token", LOGO_POL),
    Varlik("base-eth", "Ethereum", "ETH", Zincir.BASE, 18, null, "ethereum", LOGO_ETH),
    Varlik("arb-eth", "Ethereum", "ETH", Zincir.ARBITRUM, 18, null, "ethereum", LOGO_ETH),
    Varlik("op-eth", "Ethereum", "ETH", Zincir.OPTIMISM, 18, null, "ethereum", LOGO_ETH),
    Varlik("usdt-eth", "Tether", "USDT", Zincir.ETH, 6, "0xdAC17F958D2ee523a2206206994597C13D831ec7", "tether", LOGO_USDT),
    Varlik("usdc-eth", "USD Coin", "USDC", Zincir.ETH, 6, "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48", "usd-coin", LOGO_USDC),
    Varlik("usdt-bsc", "Tether", "USDT", Zincir.BSC, 18, "0x55d398326f99059fF775485246999027B3197955", "tether", LOGO_USDT),
    Varlik("usdc-bsc", "USD Coin", "USDC", Zincir.BSC, 18, "0x8AC76a51cc950d9822D68b83fE1Ad97B32Cd580d", "usd-coin", LOGO_USDC),
    Varlik("usdt-pol", "Tether", "USDT", Zincir.POLYGON, 6, "0xc2132D05D31c914a87C6611C10748AEb04B58e8F", "tether", LOGO_USDT),
    Varlik("usdc-pol", "USD Coin", "USDC", Zincir.POLYGON, 6, "0x3c499c542cEF5E3811e1192ce70d8cC03d5c3359", "usd-coin", LOGO_USDC),
    Varlik("usdc-base", "USD Coin", "USDC", Zincir.BASE, 6, "0x833589fCD6eDb6E08f4c7C32D4f71b54bdA02913", "usd-coin", LOGO_USDC),
    Varlik("usdt-arb", "Tether", "USDT", Zincir.ARBITRUM, 6, "0xFd086bC7CD5C481DCC9C85ebE478A1C0b69FCbb9", "tether", LOGO_USDT),
    Varlik("usdc-arb", "USD Coin", "USDC", Zincir.ARBITRUM, 6, "0xaf88d065e77c8cC2239327C5EDb3A432268e5831", "usd-coin", LOGO_USDC),
    Varlik("usdt-op", "Tether", "USDT", Zincir.OPTIMISM, 6, "0x94b008aA00579c1307B0EF2c499aD98a8ce58e58", "tether", LOGO_USDT),
    Varlik("usdc-op", "USD Coin", "USDC", Zincir.OPTIMISM, 6, "0x0b2C639c533813f4Aa9D7837CAf62653d097Ff85", "usd-coin", LOGO_USDC),
    Varlik("usdt-avax", "Tether", "USDT", Zincir.AVAX, 6, "0x9702230A8Ea53601f5cD2dc00fDBc13d4dF4A8c7", "tether", LOGO_USDT),
    Varlik("usdc-avax", "USD Coin", "USDC", Zincir.AVAX, 6, "0xB97EF9Ef8734C71904D8002F8b6Bc66Dd9c48a6E", "usd-coin", LOGO_USDC),
    Varlik("usdt-sol", "Tether", "USDT", Zincir.SOL, 6, "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB", "tether", LOGO_USDT),
    Varlik("usdc-sol", "USD Coin", "USDC", Zincir.SOL, 6, "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v", "usd-coin", LOGO_USDC),
)
