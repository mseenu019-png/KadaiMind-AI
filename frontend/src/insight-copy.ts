import { inr } from './format.mjs';
import { localize } from './i18n';
import type { Language } from './i18n';
import type { Insight } from './types';

export function insightCopy(item: Insight, language: Language) {
  const { product,quantity,daily,stock,days,supplier,pct,margin,old_margin }=item.facts;
  const copy: Record<Insight['type'],string[][]>={
    restock:[[`Restock ${product}`,`${product} இருப்பை நிரப்புங்கள்`,`${product} का स्टॉक भरें`],
      [`${stock} saleable units remain. Recent sales and unmet demand point to ${daily} units a day. Review a purchase of ${quantity}.`,`விற்பனைக்கான இருப்பு ${stock}. தினசரி தேவை ${daily}. ${quantity} பொருட்கள் வாங்குவதைக் கவனியுங்கள்.`,`बिक्री योग्य स्टॉक ${stock} है। हाल की बिक्री और छूटी माँग से रोज़ ${daily} इकाइयों का अनुमान है। ${quantity} इकाइयों की खरीद देखें।`]],
    rotate:[[`Rotate ${product} stock`,`${product} இருப்பைச் சுழற்றுங்கள்`,`${product} का स्टॉक घुमाएँ`],
      [`${quantity} units expire within ${days} day(s). Move the earliest-expiry saleable batch to the front.`,`${quantity} பொருட்கள் ${days} நாளில் காலாவதியாகும். முதலில் காலாவதியாகும் நல்ல இருப்பை முன் வையுங்கள்.`,`${quantity} इकाइयाँ ${days} दिन में समाप्त होंगी। सबसे पहले समाप्त होने वाला बिक्री योग्य बैच आगे रखें।`]],
    overstock:[[`Review ${product} stock`,`${product} இருப்பைப் பாருங்கள்`,`${product} स्टॉक देखें`],
      [`${stock} units are on hand against an estimated ${daily} per day. Check turnover before purchasing again.`,`கையிருப்பு ${stock}. தினசரி தேவை மதிப்பீடு ${daily}. மீண்டும் வாங்கும் முன் சரிபார்க்கவும்.`,`${stock} इकाइयाँ हैं और दैनिक अनुमान ${daily} है। फिर खरीदने से पहले बिक्री देखें।`]],
    supplier:[[`Compare ${product} suppliers`,`${product} சப்ளையர்களை ஒப்பிடுங்கள்`,`${product} के आपूर्तिकर्ता तुलना करें`],
      [`${supplier}’s last recorded unit cost rose ${pct}%. Check comparable recorded prices before reordering.`,`${supplier} கடைசிப் பதிவில் விலை ${pct}% உயர்ந்தது. மீண்டும் வாங்கும் முன் ஒப்பிடுங்கள்.`,`${supplier} की पिछली दर्ज लागत ${pct}% बढ़ी। फिर ऑर्डर करने से पहले समान दर्ज कीमतें देखें।`]],
    margin:[[`Review ${product} margin`,`${product} லாபத்தைப் பாருங்கள்`,`${product} का मार्जिन देखें`],
      [`At the current selling price, recorded costs changed unit gross profit from ${inr(old_margin)} to ${inr(margin)}.`,`தற்போதைய விற்பனை விலையில் லாபம் ${inr(old_margin)} இலிருந்து ${inr(margin)} ஆக மாறியது.`,`मौजूदा बिक्री मूल्य पर प्रति इकाई सकल लाभ ${inr(old_margin)} से ${inr(margin)} हुआ।`]],
    credit:[['Review overdue credit','காலம் கடந்த கடனைப் பாருங்கள்','समय पार उधार देखें'],
      [`${inr(item.amount)} is past its due date. Open customer credit to prepare a reminder draft.`,`${inr(item.amount)} காலம் கடந்தது. நினைவூட்டலைத் தயாரியுங்கள்.`,`${inr(item.amount)} की देय तारीख निकल चुकी है। रिमाइंडर का मसौदा तैयार करें।`]],
  };
  const [title,description]=copy[item.type];
  return {title:localize(language,title),description:localize(language,description)};
}
