package dev.djabari.growingexpensetracker.entry

/**
 * What everyday words are about, and what people call a category for it. The names are only guesses: a category is used if
 * the user has one with such a name, and none is ever made.
 */
internal object Topics {
    private class Topic(words: String, names: String) {
        val words = words.split(' ').toSet()
        val names = names.split(", ")
    }

    // The first fitting name counts, so the closest ones come first.
    private val all = listOf(
        Topic(
            "coffee kopi ngopi latte cappuccino espresso cafe café kafe starbucks tea teh boba matcha",
            "Coffee, Kopi, Café, Kafe, Drinks, Minuman, Snacks, Jajan, Food, Makan, Makanan, Eating out, Restaurant, Dining",
        ),
        Topic(
            "lunch dinner breakfast brunch supper meal meals snack snacks pizza burger sushi ramen noodles restaurant takeaway kfc mcd grabfood gofood " +
                "shopeefood makan sarapan bakso nasi mie ayam sate soto rendang pecel gado warteg warung padang martabak gorengan jajan jajanan cemilan camilan kuliner resto restoran",
            "Food, Makan, Makanan, Eating out, Makan di luar, Restaurant, Restoran, Dining, Meals, Jajan, Kuliner",
        ),
        Topic(
            "groceries grocery supermarket market minimarket pasar indomaret alfamart superindo sayur beras telur eggs susu milk bread roti buah fruit vegetables",
            "Groceries, Belanja harian, Belanja bulanan, Belanja dapur, Kebutuhan, Household, Rumah tangga, Supermarket, Belanja, Shopping, Food, Makanan, Makan",
        ),
        Topic("fuel petrol gasoline bensin pertalite pertamax solar shell spbu", "Fuel, Bensin, Petrol, BBM, Car, Mobil, Motor, Transport, Transportation, Transportasi"),
        Topic(
            "bus bis train taxi taksi uber grab gojek ojek ojol goride gocar grabbike grabcar maxim krl mrt lrt transjakarta busway angkot kereta parking parkir toll tol metro",
            "Transport, Transportation, Transportasi, Travel, Commute, Car, Mobil, Motor",
        ),
        Topic("rent kos kost kontrakan sewa mortgage kpr", "Rent, Sewa, Kos, Housing, Home, Rumah, Bills, Tagihan"),
        Topic("phone pulsa kuota mobile telkomsel", "Phone, Pulsa, Internet, Bills, Tagihan, Utilities"),
        Topic("electricity listrik pln water pdam internet wifi indihome heating bill bills tagihan", "Utilities, Listrik, Internet, Bills, Tagihan, Home, Rumah"),
        Topic(
            "doctor dokter medicine medicines obat pharmacy apotek apotik hospital dentist clinic klinik vitamin vitamins bpjs checkup",
            "Health, Kesehatan, Medical, Medicine, Obat, Doctor, Dokter",
        ),
        Topic(
            "movie movies cinema bioskop film concert konser karaoke game games netflix spotify youtube disney steam",
            "Entertainment, Hiburan, Fun, Subscriptions, Langganan, Movies, Games, Leisure",
        ),
        Topic(
            "clothes shoes shirt dress jacket baju sepatu celana kaos jaket tas shopee tokopedia lazada amazon ikea uniqlo",
            "Clothes, Pakaian, Fashion, Shopping, Belanja",
        ),
        Topic("haircut barber salon skincare cukur sabun shampoo", "Personal care, Perawatan, Beauty, Kecantikan, Health, Kesehatan"),
        Topic("school tuition course book books sekolah kuliah spp kursus les buku", "Education, Pendidikan, School, Sekolah, Books, Buku"),
        Topic("gym fitness futsal badminton bulutangkis swimming renang yoga", "Sport, Sports, Olahraga, Gym, Fitness, Health, Kesehatan"),
        Topic("gift gifts present kado hadiah donation donasi sedekah zakat infaq infak kondangan angpao", "Gifts, Hadiah, Kado, Donation, Donasi, Sedekah, Zakat, Sosial, Social"),
        Topic("flight flights hotel hostel airbnb pesawat penginapan villa", "Travel, Holiday, Liburan, Jalan-jalan, Trip, Wisata"),
        Topic("salary paycheck wage wages gaji gajian payroll", "Salary, Gaji, Income, Pemasukan, Pendapatan, Work, Kerja"),
        Topic("bonus thr commission komisi", "Bonus, THR, Salary, Gaji, Income, Pemasukan, Pendapatan"),
        Topic("dividend dividends dividen", "Dividends, Investment, Investments, Investasi, Income, Pemasukan, Pendapatan"),
    )

    /** The most likely first: a category named like something in the [notes], then what the notes are about. */
    fun guesses(notes: String): List<String> {
        val words = wordsOf(notes)
        if (words.isEmpty()) return emptyList()
        return listOf(notes) + words + words.flatMap { word -> all.filter { word in it.words }.flatMap { it.names } }.distinct()
    }

    /** How many of the [guesses] are only the words of the [notes] themselves. */
    fun ownWords(notes: String): Int = wordsOf(notes).let { if (it.isEmpty()) 0 else it.size + 1 }

    /** What people call what most of a longer [text] is about, such as the items on a receipt. Empty if one word is all there is. */
    fun mostly(text: String): List<String> {
        val words = wordsOf(text)
        val (topic, count) = all.associateWith { topic -> words.count { it in topic.words } }.maxBy { it.value }
        return if (count > 1) topic.names else emptyList()
    }

    private fun wordsOf(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }
}
