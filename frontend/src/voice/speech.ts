import { useCallback, useEffect, useRef, useState } from 'react';
import { locales } from '../i18n';
import type { Language } from '../i18n';

type Alternative = { transcript: string; confidence: number };
type SpeechResult = { isFinal: boolean; length: number; [index: number]: Alternative };
type SpeechEvent = { resultIndex: number; results: ArrayLike<SpeechResult> };
type Recognition = {
  lang: string; continuous: boolean; interimResults: boolean; maxAlternatives: number;
  onresult: ((event: SpeechEvent) => void) | null;
  onerror: ((event: {error:string}) => void) | null;
  onstart: (()=>void) | null; onend: (()=>void) | null;
  start(): void; stop(): void; abort(): void;
};
const shell = window as Window & {
  SpeechRecognition?: new()=>Recognition; webkitSpeechRecognition?: new()=>Recognition; webkitAudioContext?: typeof AudioContext;
};
const RecognitionClass = shell.SpeechRecognition || shell.webkitSpeechRecognition;
const numberToken = /\p{Nd}+(?:[.,]\p{Nd}+)*|\b(?:one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|fifteen|fifty|fourteen|forty|sixteen|sixty|thirteen|thirty|seventeen|seventy|eighteen|eighty|nineteen|ninety|twenty|hundred|thousand)\b|ஒன்று|இரண்டு|மூன்று|நான்கு|ஐந்து|ஆறு|ஏழு|எட்டு|ஒன்பது|பத்து|இருபது|முப்பது|நூறு|ஆயிரம்|एक|दो|तीन|चार|पाँच|पांच|छह|सात|आठ|नौ|दस|बीस|तीस|सौ|हज़ार|हजार/giu;

export function useVoiceCapture(language: Language, onTranscript: (text: string, uncertain: boolean)=>void) {
  const [state, setState] = useState<'idle'|'listening'|'transcribing'|'error'>('idle');
  const [text,setText] = useState('');
  const [levels,setLevels] = useState<number[]>([]);
  const [permission,setPermission] = useState('prompt');
  const [fault,setFault] = useState('');
  const capture = useRef<Recognition>();
  const context = useRef<AudioContext>();
  const stream = useRef<MediaStream>();
  const frame = useRef(0);
  const deadline = useRef(0);
  const lock = useRef(false);
  const attempt = useRef(0);
  const latest = useRef(onTranscript);
  latest.current = onTranscript;

  const release = useCallback(() => {
    window.clearTimeout(deadline.current);
    cancelAnimationFrame(frame.current);
    stream.current?.getTracks().forEach(track=>track.stop());
    stream.current = undefined;
    if (context.current?.state !== 'closed') void context.current?.close().catch(()=>undefined);
    context.current = undefined;
  }, []);
  const abort = useCallback(() => {
    attempt.current += 1;
    const recognizer = capture.current;
    capture.current = undefined;
    if (recognizer) { recognizer.onresult = recognizer.onend = recognizer.onerror = recognizer.onstart = null; recognizer.abort(); }
    release();
    lock.current = false;
    setLevels([]);
    setState('idle');
  }, [release]);

  const stop = useCallback(() => {
    if (!capture.current) { abort(); return; }
    setState('transcribing');
    release();
    try { capture.current.stop(); } catch { abort(); return; }
    deadline.current = window.setTimeout(() => {
      abort();
      setFault('Speech recognition took too long. Try again or type your message.');
      setState('error');
    }, 5500);
  }, [abort, release]);

  const start = useCallback(async () => {
    if (lock.current) return;
    setFault('');
    setText('');
    if (!RecognitionClass || !navigator.mediaDevices?.getUserMedia) {
      setFault('Speech recognition is unavailable here. You can still type your message.');
      setState('error');
      return;
    }
    lock.current = true;
    const active = ++attempt.current;
    try {
      window.speechSynthesis?.cancel();
      setState('listening');
      deadline.current = window.setTimeout(() => {
        if (attempt.current === active && !capture.current) {
          abort();
          setFault('Microphone access timed out. Check the browser permission prompt or type your message.');
          setState('error');
        }
      }, 16000);
      const input = await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true, noiseSuppression:true, autoGainControl:true}});
      if (active !== attempt.current) { input.getTracks().forEach(track=>track.stop()); return; }
      window.clearTimeout(deadline.current);
      stream.current = input;
      setPermission('granted');
      const Audio = window.AudioContext || shell.webkitAudioContext;
      if (Audio) {
        const audio = new Audio();
        context.current = audio;
        const analyzer = audio.createAnalyser();
        analyzer.fftSize = 512;
        audio.createMediaStreamSource(input).connect(analyzer);
        void audio.resume().catch(()=>undefined);
        const data = new Uint8Array(analyzer.fftSize);
        const peaks = new Array<number>(29).fill(0);
        let lastPaint = 0;
        const read = (now: number) => {
          if (now-lastPaint >= 45) {
            analyzer.getByteTimeDomainData(data);
            const rms = Math.sqrt(data.reduce((sum,value)=>sum+((value-128)/128)**2,0)/data.length);
            peaks.push(Math.min(1,rms*5)); peaks.shift();
            setLevels([...peaks]);
            lastPaint=now;
          }
          frame.current=requestAnimationFrame(read);
        };
        frame.current=requestAnimationFrame(read);
      }
      const recognizer = new RecognitionClass();
      capture.current = recognizer;
      recognizer.lang=locales[language];
      recognizer.interimResults=true;
      recognizer.continuous=true;
      recognizer.maxAlternatives=3;
      let finalText='', failed=false, uncertain=false;
      recognizer.onresult = event => {
        let partial=''; finalText='';
        for (const item of Array.from(event.results)) {
          const word=item[0].transcript.trim();
          if (item.isFinal) {
            finalText += word+' ';
            const declaredNumber=word.toLocaleLowerCase().match(numberToken)?.join(' ');
            if (declaredNumber && (item[0].confidence > 0 && item[0].confidence < .58 ||
              Array.from({length:Math.min(2,item.length)-1},(_,i)=>item[i+1]).some(alt=>{
                const other=alt.transcript.toLocaleLowerCase().match(numberToken)?.join(' ');
                return other && other !== declaredNumber && (!alt.confidence || item[0].confidence-alt.confidence < .2);
              }))) uncertain=true;
          } else partial+=word+' ';
        }
        setText((finalText+partial).trim());
      };
      recognizer.onerror=event=>{
        failed=true;
        release();
        lock.current=false;
        if (event.error==='not-allowed' || event.error==='service-not-allowed') setPermission('denied');
        const messages: Record<string,string> = {
          'not-allowed':'Microphone access was blocked. Allow microphone access in this site’s settings, or type your message.',
          'service-not-allowed':'This browser has blocked speech recognition. You can still type your message.',
          'no-speech':'I didn’t hear speech. Move closer and try again, or type your message.',
          network:'The browser speech service couldn’t connect. Type your message or try again.',
          'audio-capture':'No microphone could be used. Check your device settings or type your message.',
        };
        setFault(messages[event.error] || 'Speech recognition stopped. Try again or type your message.');
        setState('error');
      };
      recognizer.onend=()=>{
        if (active !== attempt.current) return;
        capture.current=undefined;
        release(); lock.current=false; setLevels([]);
        if (failed) return;
        setState('idle');
        if (finalText.trim()) latest.current(finalText.trim(),uncertain);
        else {
          setFault('I didn’t hear a complete message. Try again or type what you said.');
          setState('error');
        }
      };
      recognizer.start();
      deadline.current=window.setTimeout(stop,75000);
    } catch(error) {
      if (active !== attempt.current) return;
      capture.current=undefined; release(); lock.current=false;
      const denied=error instanceof DOMException && ['NotAllowedError','SecurityError'].includes(error.name);
      if (denied) setPermission('denied');
      setState('error');
      setFault(denied?'Microphone access was blocked. Allow microphone access in this site’s settings, or type a command.':'No microphone could be used. Check your device settings or type the command.');
    }
  }, [abort,language,release,stop]);

  useEffect(()=>{
    let mounted=true;
    void navigator.permissions?.query({name:'microphone' as PermissionName}).then(result=>{
      if (!mounted) return;
      setPermission(result.state);
    }).catch(()=>undefined);
    return ()=>{
      mounted=false;
      attempt.current+=1;
      const recognizer=capture.current;
      capture.current=undefined;
      if (recognizer) { recognizer.onresult=recognizer.onend=recognizer.onerror=recognizer.onstart=null; recognizer.abort(); }
      lock.current=false; release();
    };
  }, [release]);
  return { state,text,levels,permission,fault,start,stop,abort,supported:Boolean(RecognitionClass && navigator.mediaDevices?.getUserMedia) };
}

export function useSpeak(language: Language) {
  const [speaking,setSpeaking]=useState(false);
  const active=useRef<SpeechSynthesisUtterance>();
  const stop=useCallback(()=>{ active.current=undefined; window.speechSynthesis?.cancel(); setSpeaking(false); },[]);
  const speak=useCallback((message:string)=>{
    if (!window.speechSynthesis || !message) return false;
    window.speechSynthesis.cancel();
    const speech=new SpeechSynthesisUtterance(message.replaceAll('₹', language==='ta'?'ரூபாய் ':language==='hi'?'रुपये ':' rupees '));
    speech.lang=locales[language];
    const voices=window.speechSynthesis.getVoices();
    const local=voices.find(voice=>voice.lang===speech.lang) || voices.find(voice=>voice.lang.startsWith(speech.lang.slice(0,2)));
    if(local) speech.voice=local;
    speech.rate=.91;
    active.current=speech;
    const done=()=>{ if(active.current===speech){ active.current=undefined;setSpeaking(false); } };
    speech.onend=speech.onerror=done;
    setSpeaking(true); window.speechSynthesis.speak(speech);
    return true;
  },[language]);
  useEffect(()=>()=>{if(active.current)window.speechSynthesis?.cancel();},[]);
  return { speak,stop,speaking,supported:Boolean(window.speechSynthesis) };
}
