import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Bar } from 'react-chartjs-2';
import { useLanguage } from '../../context/LanguageContext';
import styles from './dashboard.module.css';

type Sample = { time: number; value: number };

export default function ParcelSimulation() {
  const { t, lang } = useLanguage();
  const [kind, setKind] = useState('');
  const [minimum, setMinimum] = useState('10');
  const [maximum, setMaximum] = useState('25');
  const [seconds, setSeconds] = useState('2');
  const [running, setRunning] = useState(false);
  const [samples, setSamples] = useState<Sample[]>([]);
  const [seriesName, setSeriesName] = useState('');
  const timer = useRef<number | null>(null);
  useEffect(() => () => {
    if (timer.current !== null) window.clearInterval(timer.current);
  }, []);

  function submit(event: FormEvent) {
    event.preventDefault();
    if (timer.current !== null) {
      window.clearInterval(timer.current);
      timer.current = null;
      setRunning(false);
      return;
    }
    const low = Number(minimum);
    const high = Number(maximum);
    const sample = (): Sample => {
      const fraction = Math.random();
      const value = low === high ? low : (1 - fraction) * low + fraction * high;
      return { time: Date.now(), value };
    };
    setSeriesName(kind.trim() || t('sim.temperature'));
    setSamples([sample()]);
    setRunning(true);
    timer.current = window.setInterval(() => {
      const next = sample();
      setSamples(previous => [...previous.slice(-19), next]);
    }, Number(seconds) * 1000);
  }

  const locale = lang === 'sl' ? 'sl-SI' : 'en-GB';
  const time = (stamp: number) => new Date(stamp).toLocaleTimeString(locale);
  const last = samples[samples.length - 1];
  return (
    <section className={`${styles.analysisPanel} ${styles.simPanel}`}>
      <h2>{t('sim.title')}</h2>
      <form className={styles.simForm} onSubmit={submit}>
        <label className={styles.cropPlanField}>{t('sim.kind')}
          <input value={kind} placeholder={t('sim.temperature')} disabled={running}
            onChange={event => setKind(event.target.value)} />
        </label>
        <label className={styles.cropPlanField}>{t('sim.min')}
          <input type="number" step="any" required value={minimum} disabled={running}
            onChange={event => setMinimum(event.target.value)} />
        </label>
        <label className={styles.cropPlanField}>{t('sim.max')}
          <input type="number" step="any" required min={minimum} value={maximum} disabled={running}
            onChange={event => setMaximum(event.target.value)} />
        </label>
        <label className={styles.cropPlanField}>{t('sim.interval')}
          <input type="number" min="1" max="2147483" step="1" required value={seconds} disabled={running}
            onChange={event => setSeconds(event.target.value)} />
        </label>
        <button type="submit" className={styles.cropPlanAddBtn}>{t(running ? 'sim.stop' : 'sim.start')}</button>
      </form>
        <p className={styles.simReading}>{last ? <><strong>{seriesName}</strong> · {last.value.toLocaleString(locale, { maximumFractionDigits: 2 })} · {time(last.time)}</> : '—'}</p>
        <div style={{ height: 180 }}>
          <Bar data={{ labels: samples.map(s => time(s.time)), datasets: [{
            label: seriesName, data: samples.map(s => s.value), backgroundColor: '#15805c', maxBarThickness: 32
          }] }} options={{ responsive: true, maintainAspectRatio: false, animation: false,
            plugins: { legend: { display: false } } }} />
        </div>
    </section>
  );
}
