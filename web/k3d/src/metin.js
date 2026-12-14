// Kuklanın sözleri ve hafızası (web 2D sürümüyle aynı anahtarları kullanır: aynı tarayıcıda hafıza ortaktır)
export const depo = {
  al(k) { try { return localStorage.getItem(k); } catch { return null; } },
  koy(k, v) { try { v == null ? localStorage.removeItem(k) : localStorage.setItem(k, v); } catch {} },
};
export const rs = a => a[(Math.random() * a.length) | 0];
export const SOZ = {
  selam: ["Merhaba! Ben senin stres kuklanım.", "Hadi, içini dök bakalım.", "Bugün kime sinirlendin?"],
  tokat: ["Ay!", "Bu da neydi?!", "Tamam, anladım!", "Yüzüme değil!", "Hey! Ayıp oluyor!"],
  ofke: ["YETER ARTIK!", "Bir daha vurursan görürsün!", "Sinirlendim ama!"],
  tut: ["Bırak beni!", "İndir beni yere!", "Nereye götürüyorsun?!", "Başım dönüyor!"],
  firlat: ["Aaaaaaa!", "Uçuyorum!", "Yerçekimi beni seviyor..."],
  bicak: ["Ahh! O keskin!", "Kesme beni!", "Bu iz kalır ama!", "Sargı bezi lazım!", "Ay ay ay!"],
  sapla: ["Ahhh!", "Bıçağı çıkar!", "Bu çok acıttı!"],
  karin: ["Bu... benim içim mi?!", "Lütfen kapat şunu!", "Organlarım üşüyor!", "Orası açık kalmamalı!"],
  organ: ["{O}! Bırak onu!", "Hey, o benim {o}!", "{O} lazım bana!", "Geri koy onu!"],
  organKop: ["{O} gitti!", "{O}... geri dikebilir misin?", "Şimdi {o} olmadan ne yapacağım?!"],
  bagirsak: ["Bağırsaklarım dışarıda!", "Onlar içeride kalmalıydı!", "Toplayın şunları!"],
  kolKop: ["Kolum! KOLUM!", "Kolum nereye gitti?!", "Bir şey eksik gibi..."],
  bacakKop: ["Bacağım! Nasıl yürüyeceğim?!", "Bacağım gitti!", "Ayağa kalkamıyorum!"],
  balyoz: ["Of kafam...", "Yıldızlar görüyorum...", "Kulaklarım çınlıyor."],
  ates: ["Vuruldum!", "Bu çok acıttı!", "Çelik yelek giymeliydim!"],
  bomba: ["O ne? Bomba mı?!", "Hayır hayır hayır!", "Kaçmam lazım!"],
  alev: ["Yanıyorum!", "Sıcak! Sıcak!", "Su! Su getirin!"],
  sok: ["Bzzzzzt!", "Elektriiiik!", "Saçlarım diken diken!"],
  testere: ["Testere mi?! Ciddi misin?!", "Dur! Konuşalım!", "O sesi hiç sevmedim!"],
  bitkin: ["Başım dönüyor...", "Çok kan kaybettim...", "Gözlerim kararıyor..."],
  bos: ["Sıkıldım...", "Hadi, bir şey yap.", "Stresin geçti mi?", "Bugün nasıl geçti?", "Beni unuttun mu?", "Burada öylece duruyorum..."],
  kalk: ["Hâlâ ayaktayım!", "Bu kadar mı?", "Pes etmem!", "Daha güçlü vur!"],
  dus: ["Ahh, yere düştüm!", "Of, belim...", "Kalkmama yardım et!"],
  olum: ["Ahh... son sözüm...", "Veda vakti...", "Işığı görüyorum..."],
  kask: ["Ha! Kaskım var!", "Tınnn! Hiçbir şey olmadı!", "Kask işe yarıyor!", "Kafama işlemez!"],
  kaskGitti: ["Kaskım! Kaskım uçtu!", "Hayır! Kaskım gitti!", "Şimdi korumasızım!"],
  zirh: ["Zırhım var, işlemez!", "Hah! Çelik yelek!", "Gıdıklıyor sadece!", "Boşuna uğraşma!"],
  zirhGitti: ["Zırhım parçalandı!", "Yeleğim gitti!", "Bu kadar sağlam değilmiş!"],
};
export const SOZ_U = {
  selam: ["Neredeyim? Burası hastane mi?", "Doktor? Narkoz verdiniz mi?!", "Bu sedye neden bu kadar soğuk?", "Ameliyat mı olacağım? Kimse bana sormadı!"],
  nester: ["Neşter mi o?!", "Hissediyorum! Narkoz tutmadı!", "Ahh! Yavaş!", "Orası benim karnım!", "Keskin! Çok keskin!"],
  karin: ["Karnımı açtın!", "İçimi görüyor musun?", "Rüzgâr giriyor içeri!", "Bu... benim içim mi?!"],
  gogus: ["Kalbimi görebiliyor musun?", "Kaburgalarımı ayırdın!", "Göğsüm açık kaldı!"],
  organ: {
    kalp: ["Kalbime dokunma!", "Kalbim elinde atıyor!", "O benim tek kalbim!"], akciger: ["Nefes... alamıyorum!", "Akciğerim! Hava lazım!"],
    karaciger: ["Karaciğerim! Ona ihtiyacım var!", "Karaciğer kocaman ya!"], safra: ["Safra kesem patlarsa yandık!", "O yeşil şey ne?!"],
    mide: ["Midem! Daha yeni yemek yemiştim!", "Midem bulanıyor!"], dalak: ["Dalak mı? Ne işe yarıyordu o?", "Dalağımı da mı alıyorsun?!"],
    pankreas: ["Pankreas! Şekerim fırlayacak!", "Onun adını bile bilmiyordum!"], bobrek: ["Böbreğimi satma!", "Karaborsaya mı götürüyorsun?!", "İki tane var diye birini alma!"],
    mesane: ["Tuvaletim geldi!", "Dikkat! O dolu!"], ince: ["Bağırsaklarım metrelerce uzunmuş!", "Çekmeye devam etme!", "Ne kadar uzun bu?!"],
    kalin: ["Dikkat! O dolu!", "Orayı kesme, pişman olursun!", "Kalın bağırsağım!"] },
  damar: ["Damarımı kestin!", "Kan fışkırıyor!", "Tampon! Tampon lazım!"],
  kopar: ["AAAAH! Kopardın!", "Söktün onu!", "O yerinden çıkmamalıydı!", "ACIYOR!"],
  tepsi: ["{O} tepside... Geri koyar mısın?", "Organlarımı koleksiyon mu yapıyorsun?!", "{O} gitti!", "Bunları geri dikeceksin değil mi?"],
  geriTak: ["Geri taktın! Teşekkürler doktor!", "Oh, yerine oturdu.", "Bu sefer düzgün dik!"],
  diski: ["Iyy! O koku ne?!", "Sedyeyi kirlettin!", "Tuvalete gidecektim zaten...", "Ameliyathane kokuyor!"],
  mide: ["Midemdekiler döküldü!", "Kahvaltım dışarıda!"],
  idrar: ["Altıma kaçırdım... ama içeriden!", "Mesanem patladı!"],
  safra: ["Safra! Her yer yeşil!", "Acı acı bir şey aktı!"],
  kesik: ["{O}! Kesme onu!", "{O} kanıyor!", "{O} delindi!"],
  bagirsakKes: ["Bağırsağımı ikiye böldün!", "Şimdi nasıl sindireceğim?!"],
  sok: ["Bzzzt! Uyandım!", "Kalbim fırladı!", "Elektrik çarptı!"],
  canlan: ["Geri döndüm!", "Ne oldu? Öldüm mü?", "Işıktan geri çağırdın!"],
  tokat: ["Uyanığım zaten!", "Ay! Bir de tokat mı?!", "Hasta haklarım var!"],
  bitkin: ["Başım dönüyor...", "Çok kan kaybettim...", "Gözlerim kararıyor..."],
  nefes: ["Nefes... alamıyorum...", "Ciğerlerim nerede?!"],
  olumsuz: ["Kalbim yok ama yaşıyorum?!", "Ölemiyorum bile!", "Bu nasıl ölümsüzlük?!"],
  bos: ["Bitirdin mi doktor?", "Dikiş atacak mısın?", "Sigortam bunu karşılıyor mu?", "Kapatır mısın artık?", "Ameliyat ne zaman bitiyor?"],
  olum: ["Ahh... son sözüm...", "Veda vakti...", "Işığı görüyorum..."],
};
export const Hafiza = {
  A: ["ziyaret", "son", "olum", "kafa", "uzuv", "organ", "yanik", "bomba", "tokat", "ulti", "puan", "kask"],
  oku(k) { return +(depo.al("kukla_h_" + k) || 0) || 0; },
  koy(k, v) { depo.koy("kukla_h_" + k, String(v)); },
  ekle(k, n = 1) { this.koy(k, this.oku(k) + n); },
  olay(e) { depo.koy("kukla_h_olay", e); if (this.A.includes(e)) this.ekle(e); },
  alet(a) { depo.koy("kukla_h_alet", a); },
  sifirla() { for (const k of this.A) depo.koy("kukla_h_" + k, null); depo.koy("kukla_h_olay", null); depo.koy("kukla_h_alet", null); },
  selam(ad0, ult) {
    const z = this.oku("ziyaret"), ad = (ad0 || "").trim(), gecen = (Date.now() - this.oku("son")) / 1000;
    this.ekle("ziyaret"); this.koy("son", Date.now());
    if (!z) return ad ? `Merhaba! Ben ${ad}. Bana iyi davranacaksın, değil mi?` : "Merhaba! Ben senin stres kuklanım.";
    const bas = ult ? ["Yine mi sen?! Yine mi ameliyat?!", "Yine mi sen?! Narkoz falan yok mu?!", "Ah hayır... doktor yine sensin!"]
      : ["Yine mi sen?!", "Ah hayır... yine sen!", "Yine mi sen?! Daha yeni iyileşmiştim!", "Sen mi geldin? Saklanacak yer yok mu?!"];
    const ek = [], so = { kafa: "Geçen sefer kafamı patlattın, hâlâ başım ağrıyor!", organ: "Organlarımı yerine dikmeleri üç gün sürdü!", uzuv: "Kolumu bacağımı yeni taktırdım, sakın!",
      yanik: "Yanıklarım daha yeni iyileşti!", bomba: "Bomba yok, değil mi? Söz ver!", olum: "Geçen sefer beni öldürdün, hatırlıyor musun?!", tokat: "Yanağım hâlâ kıpkırmızı!",
      ulti: "Dikişlerim daha yeni alındı!", kask: "Bu sefer kaskımı sıkı bağladım!" }[depo.al("kukla_h_olay")];
    if (so) ek.push(so);
    const al = depo.al("kukla_h_alet"); if (al) ek.push(`Bugün ${al.toLocaleLowerCase("tr")} yok, tamam mı?!`);
    if (gecen >= 0 && gecen < 120) ek.push("Daha yeni gittin, geri mi döndün?!"); else if (gecen > 3 * 86400) ek.push(`${Math.floor(gecen / 86400)} gündür yoktun, tam iyileşmiştim!`);
    const ol = this.oku("olum"); if (ol >= 3) ek.push(`Beni tam ${ol} kez öldürdün!`);
    if (z >= 9) ek.push(`Bu ${z + 1}. gelişin! Bir terapiste görün!`);
    if (ad) ek.push(`Ben ${ad} değilim, yanlış kişi!`);
    if (!ek.length) return rs(bas);
    return rs(bas) + " " + (so && Math.random() < .55 ? ek[0] : rs(ek));
  },
  ultiSelam() {
    if (!this.oku("ulti")) return null; const n = this.oku("organ");
    return rs([n > 0 ? `Yine mi ameliyat?! Geçen sefer ${n} organımı aldın!` : "Yine mi ameliyat?!", "Yine mi sen?! Narkoz falan yok mu?!", "Ah hayır... doktor yine sensin!", "Dikişlerim daha yeni alındı, yine mi?!"]);
  },
  ozet() {
    return [["👋 Ziyaret", "ziyaret"], ["💀 Öldürme", "olum"], ["🧠 Kafa patlatma", "kafa"], ["🦴 Kopan uzuv", "uzuv"], ["🫀 Sökülen organ", "organ"], ["💣 Bomba", "bomba"],
      ["🔥 Yakma", "yanik"], ["👋 Tokat serisi", "tokat"], ["⛑️ Uçan kask", "kask"], ["☠️ Ameliyat", "ulti"], ["💥 Toplam puan", "puan"]].map(([a, k]) => [a, this.oku(k)]);
  },
};
