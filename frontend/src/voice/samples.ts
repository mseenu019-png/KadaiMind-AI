import type { Language } from '../i18n';
export const demoCommand = 'Innaiku ten customers milk kettanga, stock illa. Ravi 500 rupees kadan vangirukan. Naalaiku 20 milk packets order pannanum.';
export const sampleCommands: Record<Language, string[]> = {
  en: ['Ten customers asked for milk, out of stock.', 'Ravi took 500 rupees on credit.', 'How is my business today?', 'I have 2,000 rupees. What should I buy?'],
  ta: ['இன்று பத்து பேர் பால் கேட்டார்கள், இருப்பு இல்லை.', 'ரவி ஐநூறு ரூபாய் கடன்.', 'வியாபாரம் எப்படி?', 'பால் இருப்பு எவ்வளவு?'],
  hi: ['दस ग्राहकों ने दूध माँगा, स्टॉक खत्म।', 'रवि ने पाँच सौ रुपये उधार लिए।', 'दुकान कैसी है?', 'दूध का कितना स्टॉक है?'],
  tanglish: [demoCommand, 'Ravi 150 roobai thiruppi kuduthaar.', 'Paal stock irukka?', 'Business eppadi?'],
  hinglish: ['Aaj das log doodh maang rahe the, stock khatam.', 'Ravi ne paanch sau rupaye udhar liya.', 'Doodh ka stock kitna?', 'Dukaan ki purchase plan, budget 2000 rupees.'],
};
