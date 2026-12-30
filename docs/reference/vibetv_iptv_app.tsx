import React, { useState, useEffect, useRef, useMemo, useCallback } from 'react';
import {
  Play,
  Pause,
  Volume2,
  VolumeX,
  Subtitles,
  Heart,
  Calendar,
  Maximize,
  Minimize,
  Search,
  Tv,
  ChevronLeft,
  ChevronRight,
  ChevronDown,
  X,
  Film,
  Trophy,
  Newspaper,
  Music,
  Compass,
  UtensilsCrossed,
  Settings,
  Palette,
  RotateCcw,
  RotateCw,
  Bell,
  BellRing,
  Moon,
  Info,
  Headphones,
  Gauge,
  Sparkles,
  Check,
  Clock,
  SlidersHorizontal,
  ArrowRight,
  Radio,
  Star,
  ThumbsUp,
  ThumbsDown,
  Eye,
  EyeOff,
  Signal,
} from 'lucide-react';

// --- 4 LIVE KLEURTHEMA'S ---
const THEMES = {
  midnight: {
    id: 'midnight',
    name: 'Midnight Neon',
    desc: 'Diep donkerblauw met paars/cyaan neon',
    bg: '#05050b',
    surface: 'rgba(13, 14, 28, 0.84)',
    accent: '#a855f7',
    accentSecondary: '#06b6d4',
    glow: 'rgba(168, 85, 247, 0.45)',
    border: 'rgba(168, 85, 247, 0.35)',
    swatches: ['#05050b', '#a855f7', '#06b6d4'],
  },
  oled: {
    id: 'oled',
    name: 'OLED Pure',
    desc: 'Echt pikzwart met elektrisch blauw',
    bg: '#000000',
    surface: 'rgba(8, 10, 14, 0.88)',
    accent: '#3b82f6',
    accentSecondary: '#e2e8f0',
    glow: 'rgba(59, 130, 246, 0.42)',
    border: 'rgba(59, 130, 246, 0.35)',
    swatches: ['#000000', '#3b82f6', '#e2e8f0'],
  },
  amber: {
    id: 'amber',
    name: 'Amber Cinema',
    desc: 'Warm antraciet met goud/amber bioscoop-glow',
    bg: '#0b0907',
    surface: 'rgba(20, 16, 12, 0.86)',
    accent: '#f59e0b',
    accentSecondary: '#fb923c',
    glow: 'rgba(245, 158, 11, 0.42)',
    border: 'rgba(245, 158, 11, 0.35)',
    swatches: ['#0b0907', '#f59e0b', '#fb923c'],
  },
  aurora: {
    id: 'aurora',
    name: 'Aurora Emerald',
    desc: 'Donker leigrijs met noorderlicht-accenten',
    bg: '#040a0a',
    surface: 'rgba(8, 20, 18, 0.84)',
    accent: '#10b981',
    accentSecondary: '#2dd4bf',
    glow: 'rgba(16, 185, 129, 0.42)',
    border: 'rgba(16, 185, 129, 0.35)',
    swatches: ['#040a0a', '#10b981', '#2dd4bf'],
  },
};

// --- CATEGORIEËN ---
const CATEGORIES = [
  { id: 'Alles', label: 'Alles', icon: Tv },
  { id: 'Favorieten', label: 'Favorieten', icon: Heart },
  { id: 'Film & Series', label: 'Film & Series', icon: Film },
  { id: 'Sport', label: 'Sport', icon: Trophy },
  { id: 'Documentaire', label: 'Documentaire', icon: Compass },
  { id: 'Nieuws', label: 'Nieuws', icon: Newspaper },
  { id: 'Muziek', label: 'Muziek', icon: Music },
  { id: 'Lifestyle', label: 'Koken', icon: UtensilsCrossed },
];

// --- MEERDERE IPTV-BRONNEN PER ZENDER ---
const DEFAULT_SOURCES = [
  { id: 'ziggo-4k', label: 'Ziggo 4K', quality: '4K HDR', bitrate: '18 Mbps', ping: '14ms', status: 'Stabiel' },
  { id: 'nlziet-fhd', label: 'NLZiet', quality: '1080p', bitrate: '8.5 Mbps', ping: '22ms', status: 'Stabiel' },
  { id: 'canal-plus', label: 'Canal+', quality: '1080p', bitrate: '10 Mbps', ping: '31ms', status: 'Backup' },
  { id: 'npo-hd', label: 'NPO HD', quality: '720p', bitrate: '4.8 Mbps', ping: '18ms', status: 'Snel' },
];

// --- 8 ZENDERS MET REALISTISCHE PROGRAMMA-STILLS & EPG ---
const INITIAL_CHANNELS = [
  {
    id: 'ziggo-sport-4k',
    number: 1,
    name: 'Ziggo Sport 4K',
    category: 'Sport',
    quality: '4K HDR',
    audio: 'Dolby Atmos • NL',
    accentColor: '#a855f7',
    glowColor: 'rgba(168, 85, 247, 0.45)',
    fallbackGradient: 'linear-gradient(135deg, #2e1065 0%, #09090b 60%, #7c2d12 100%)',
    stillUrl:
      'https://images.unsplash.com/photo-1508098682722-e99c43a406b2?auto=format&fit=crop&w=1400&q=85',
    currentProgram: {
      title: 'Champions League: Live Topwedstrijd',
      subtitle: 'Rechtstreeks vanuit het stadion in haarscherpe 4K HDR met live tactische analyses.',
      start: '20:45',
      end: '22:45',
      progress: 86,
    },
    nextProgram: { title: 'Hoogtepunten & Analyses', start: '22:45', end: '23:30' },
    laterProgram: { title: 'Rondo Late Night', start: '23:30', end: '00:30' },
    viewers: '1.4M',
  },
  {
    id: 'cinema-premier',
    number: 2,
    name: 'Cinema Premier',
    category: 'Film & Series',
    quality: '4K HDR',
    audio: 'Dolby Atmos • EN',
    accentColor: '#ec4899',
    glowColor: 'rgba(236, 72, 153, 0.45)',
    fallbackGradient: 'linear-gradient(135deg, #500724 0%, #09090b 60%, #312e81 100%)',
    stillUrl:
      'https://images.unsplash.com/photo-1518709268805-4e9042af9f23?auto=format&fit=crop&w=1400&q=85',
    currentProgram: {
      title: 'Cyber Horizon (2026)',
      subtitle: 'In een neonverlichte metropool ontdekt een data-analist een signaal uit de toekomst.',
      start: '20:00',
      end: '22:15',
      progress: 62,
    },
    nextProgram: { title: 'De Laatste Reiziger', start: '22:15', end: '00:05' },
    laterProgram: { title: 'Nocturne Director’s Cut', start: '00:05', end: '02:00' },
    viewers: '680K',
  },
  {
    id: 'discovery-earth',
    number: 3,
    name: 'Discovery Earth 4K',
    category: 'Documentaire',
    quality: '4K HDR',
    audio: 'Stereo Hi-Fi • EN',
    accentColor: '#06b6d4',
    glowColor: 'rgba(6, 182, 212, 0.42)',
    fallbackGradient: 'linear-gradient(135deg, #083344 0%, #09090b 65%, #0c4a6e 100%)',
    stillUrl:
      'https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?auto=format&fit=crop&w=1400&q=85',
    currentProgram: {
      title: 'Ongetemde Bergen: De Himalaya',
      subtitle: 'Een adembenemende expeditie langs de hoogste toppen en zeldzame sneeuwluipaarden.',
      start: '20:30',
      end: '21:30',
      progress: 35,
    },
    nextProgram: { title: 'Diepzee Geheimen', start: '21:30', end: '22:30' },
    laterProgram: { title: 'Noorderlicht Expeditie', start: '22:30', end: '23:30' },
    viewers: '412K',
  },
  {
    id: 'nos-live-24',
    number: 4,
    name: 'NPO 1 • NOS Live',
    category: 'Nieuws',
    quality: '1080p',
    audio: 'Stereo • NL',
    accentColor: '#3b82f6',
    glowColor: 'rgba(59, 130, 246, 0.45)',
    fallbackGradient: 'linear-gradient(135deg, #172554 0%, #09090b 60%, #7f1d1d 100%)',
    stillUrl:
      'https://images.unsplash.com/photo-1495020689067-958852a7765e?auto=format&fit=crop&w=1400&q=85',
    currentProgram: {
      title: 'NOS Journaal & Live Duiding',
      subtitle: 'Het belangrijkste binnen- en buitenlandse nieuws, rechtstreeks vanuit Hilversum.',
      start: '20:00',
      end: '20:55',
      progress: 74,
    },
    nextProgram: { title: 'Nieuwsuur Live', start: '20:55', end: '21:45' },
    laterProgram: { title: 'Op1 Talkshow', start: '21:45', end: '22:55' },
    viewers: '1.1M',
  },
  {
    id: 'vibe-music-live',
    number: 5,
    name: 'Vibe Music Live',
    category: 'Muziek',
    quality: '4K HDR',
    audio: 'Spatial Audio',
    accentColor: '#8b5cf6',
    glowColor: 'rgba(139, 92, 246, 0.48)',
    fallbackGradient: 'linear-gradient(135deg, #3b0764 0%, #09090b 60%, #831843 100%)',
    stillUrl:
      'https://images.unsplash.com/photo-1470225620780-dba8ba36b745?auto=format&fit=crop&w=1400&q=85',
    currentProgram: {
      title: 'Midnight Festival: Live Mainstage',
      subtitle: 'Non-stop live dj-sets, laser shows en de beste elektronische releases van dit moment.',
      start: '20:00',
      end: '23:00',
      progress: 29,
    },
    nextProgram: { title: 'Acoustic Sessions', start: '23:00', end: '00:00' },
    laterProgram: { title: 'Club Classics 24/7', start: '00:00', end: '02:00' },
    viewers: '315K',
  },
  {
    id: 'chef-24-kitchen',
    number: 6,
    name: 'Taste & Fire TV',
    category: 'Lifestyle',
    quality: '1080p',
    audio: 'Stereo • NL',
    accentColor: '#f59e0b',
    glowColor: 'rgba(245, 158, 11, 0.4)',
    fallbackGradient: 'linear-gradient(135deg, #78350f 0%, #09090b 65%, #450a0a 100%)',
    stillUrl:
      'https://images.unsplash.com/photo-1555939594-58d7cb561ad1?auto=format&fit=crop&w=1400&q=85',
    currentProgram: {
      title: 'Streetfood Masters: Tokyo & Napels',
      subtitle: 'Topchefs reizen langs verborgen eettentjes op zoek naar het perfecte vuurgerecht.',
      start: '20:15',
      end: '21:15',
      progress: 55,
    },
    nextProgram: { title: 'De Perfecte Pasta', start: '21:15', end: '22:00' },
    laterProgram: { title: 'Nachtkeuken Live', start: '22:00', end: '23:00' },
    viewers: '188K',
  },
  {
    id: 'ocean-wild-4k',
    number: 7,
    name: 'Blue Planet TV',
    category: 'Documentaire',
    quality: '4K HDR',
    audio: 'Dolby Atmos • EN',
    accentColor: '#10b981',
    glowColor: 'rgba(16, 185, 129, 0.4)',
    fallbackGradient: 'linear-gradient(135deg, #064e3b 0%, #09090b 65%, #0c4a6e 100%)',
    stillUrl:
      'https://images.unsplash.com/photo-1518837695005-2083093ee35b?auto=format&fit=crop&w=1400&q=85',
    currentProgram: {
      title: 'Koraalriffen in de Stille Oceaan',
      subtitle: 'Ontdek het kleurrijke ecosysteem onder de golven in adembenemend 4K-detail.',
      start: '20:00',
      end: '21:00',
      progress: 82,
    },
    nextProgram: { title: 'Wilde Kustlijnen', start: '21:00', end: '22:00' },
    laterProgram: { title: 'Nachtleven op de Bodem', start: '22:00', end: '23:00' },
    viewers: '240K',
  },
  {
    id: 'series-gold-hd',
    number: 8,
    name: 'Nordic Noir Series',
    category: 'Film & Series',
    quality: '4K HDR',
    audio: 'Dolby Atmos • NL/EN',
    accentColor: '#6366f1',
    glowColor: 'rgba(99, 102, 241, 0.45)',
    fallbackGradient: 'linear-gradient(135deg, #1e1b4b 0%, #09090b 65%, #0f172a 100%)',
    stillUrl:
      'https://images.unsplash.com/photo-1485846234645-a62644f84728?auto=format&fit=crop&w=1400&q=85',
    currentProgram: {
      title: 'De Brug: S3 • Aflevering 4',
      subtitle: 'Een mysterieuze vondst bij zonsopgang leidt naar een oude zaak in Kopenhagen.',
      start: '21:00',
      end: '22:00',
      progress: 44,
    },
    nextProgram: { title: 'De Brug: S3 • Aflevering 5', start: '22:00', end: '23:00' },
    laterProgram: { title: 'Achter de Schermen', start: '23:00', end: '23:45' },
    viewers: '520K',
  },
];

// --- HELPER: Programma-still met fallback-gradient & Ken Burns auto-play ---
const ProgramStillImage = ({ src, alt, fallbackGradient, isPlaying, isActive }) => {
  const [hasError, setHasError] = useState(false);

  if (hasError || !src) {
    return (
      <div
        className="w-full h-full flex items-center justify-center"
        style={{ background: fallbackGradient }}
      >
        <Tv className="w-12 h-12 text-white/25" />
      </div>
    );
  }

  return (
    <img
      src={src}
      alt={alt}
      onError={() => setHasError(true)}
      className={`w-full h-full object-cover transition-transform duration-1000 ${
        isActive && isPlaying ? 'animate-kenburns' : 'scale-100'
      }`}
      draggable={false}
    />
  );
};

// --- HELPER: Format live tijdcode (MM:SS) ---
const formatTimecode = (totalSeconds) => {
  const abs = Math.max(0, Math.floor(totalSeconds));
  const hrs = Math.floor(abs / 3600);
  const mins = Math.floor((abs % 3600) / 60);
  const secs = abs % 60;
  const pad = (n) => String(n).padStart(2, '0');
  return hrs > 0 ? `${pad(hrs)}:${pad(mins)}:${pad(secs)}` : `${pad(mins)}:${pad(secs)}`;
};

// --- HELPER: Laad voorkeuren veilig uit localStorage ---
const loadStorage = (key, fallback) => {
  try {
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : fallback;
  } catch {
    return fallback;
  }
};

// --- DEFAULT INSTELLINGEN ---
const DEFAULT_SETTINGS = {
  defaultQuality: '4K HDR',
  hardwareAccel: true,
  glowIntensity: 60,
  audioLang: 'Nederlands',
  surroundMode: 'Dolby Atmos',
  subtitleLang: 'Uit', // Uit | Nederlands | Engels
  subtitleSize: 'Normaal', // Klein | Normaal | Groot
  subtitleBg: 'Donker', // Transparant | Donker
  autoPlayCarousel: true,
  autoHideControls: false,
  instantZap: true,
};

// --- HOOFDCOMPONENT: VibeTV ---
export default function App() {
  const [channels] = useState(INITIAL_CHANNELS);
  const [activeIndex, setActiveIndex] = useState(0);
  const [selectedCategory, setSelectedCategory] = useState('Alles');
  const [searchQuery, setSearchQuery] = useState('');
  const [isSearchOpen, setIsSearchOpen] = useState(false);

  // Opgeslagen state
  const [themeId, setThemeId] = useState(() => loadStorage('vibetv_theme', 'midnight'));
  const [favorites, setFavorites] = useState(() =>
    loadStorage('vibetv_favorites', ['ziggo-sport-4k', 'cinema-premier'])
  );
  const [reminders, setReminders] = useState(() =>
    loadStorage('vibetv_reminders', [
      {
        id: 'cinema-premier-next',
        channelId: 'cinema-premier',
        channelName: 'Cinema Premier',
        title: 'De Laatste Reiziger',
        start: '22:15',
      },
    ])
  );
  const [settings, setSettings] = useState(() => ({
    ...DEFAULT_SETTINGS,
    ...loadStorage('vibetv_settings', {}),
  }));
  const [watchedEpisodes, setWatchedEpisodes] = useState(() =>
    loadStorage('vibetv_watched', ['ziggo-sport-4k-s02e01'])
  );
  const [ratings, setRatings] = useState(() =>
    loadStorage('vibetv_ratings', {})
  );
  const [selectedSeason, setSelectedSeason] = useState(2);

  // Player state
  const [isPlaying, setIsPlaying] = useState(true);
  const [volume, setVolume] = useState(75);
  const [isMuted, setIsMuted] = useState(false);
  const [timeshiftOffset, setTimeshiftOffset] = useState(0); // in seconden (<= 0)
  const [playbackRate, setPlaybackRate] = useState(1);
  const [audioTrack, setAudioTrack] = useState('Dolby Atmos • NL');
  const [qualityMode, setQualityMode] = useState('4K HDR');
  const [isFocusFullscreen, setIsFocusFullscreen] = useState(false);
  const [liveSeconds, setLiveSeconds] = useState(1425);

  // Zero-UI Volledig Scherm Aflevering State
  const [activeEpisode, setActiveEpisode] = useState(null); // { id, code, title, duration, progress, desc, stillUrl, channelId, channelName }
  const [cinemaControlsVisible, setCinemaControlsVisible] = useState(false);
  const [cinemaHintVisible, setCinemaHintVisible] = useState(false);
  const cinemaHideTimerRef = useRef(null);
  const cinemaHintTimerRef = useRef(null);

  // UI Overlays & Menus
  const [isEpgOpen, setIsEpgOpen] = useState(false);
  const [isSettingsOpen, setIsSettingsOpen] = useState(false);
  const [infoChannel, setInfoChannel] = useState(null);
  const [isCcPopoverOpen, setIsCcPopoverOpen] = useState(false);
  const [isSleepPopoverOpen, setIsSleepPopoverOpen] = useState(false);
  const [isSourcePopoverOpen, setIsSourcePopoverOpen] = useState(false);
  const [selectedSourceId, setSelectedSourceId] = useState(DEFAULT_SOURCES[0].id);
  const [isCategoryDropdownOpen, setIsCategoryDropdownOpen] = useState(false);
  const [sleepMinutesLeft, setSleepMinutesLeft] = useState(null); // null | number | 'end'
  const [isSleeping, setIsSleeping] = useState(false);
  const [reminderAlert, setReminderAlert] = useState(null);
  const [showUpNext, setShowUpNext] = useState(true);
  const [toast, setToast] = useState(null);

  const searchInputRef = useRef(null);
  const theme = THEMES[themeId] || THEMES.midnight;
  const ccEnabled = settings.subtitleLang !== 'Uit';
  const activeSource = DEFAULT_SOURCES.find((s) => s.id === selectedSourceId) || DEFAULT_SOURCES[0];
  const isLiveMode = !activeEpisode;

  // Bewaar in localStorage
  useEffect(() => {
    try {
      localStorage.setItem('vibetv_theme', JSON.stringify(themeId));
      localStorage.setItem('vibetv_favorites', JSON.stringify(favorites));
      localStorage.setItem('vibetv_reminders', JSON.stringify(reminders));
      localStorage.setItem('vibetv_settings', JSON.stringify(settings));
      localStorage.setItem('vibetv_watched', JSON.stringify(watchedEpisodes));
      localStorage.setItem('vibetv_ratings', JSON.stringify(ratings));
    } catch {
      // negeer storage fouten in sandbox
    }
  }, [themeId, favorites, reminders, settings, watchedEpisodes, ratings]);

  // Gefilterde zenders
  const filteredChannels = useMemo(() => {
    return channels.filter((ch) => {
      const catMatch =
        selectedCategory === 'Alles'
          ? true
          : selectedCategory === 'Favorieten'
          ? favorites.includes(ch.id)
          : ch.category === selectedCategory;

      const q = searchQuery.trim().toLowerCase();
      const searchMatch =
        !q ||
        ch.name.toLowerCase().includes(q) ||
        ch.category.toLowerCase().includes(q) ||
        ch.currentProgram.title.toLowerCase().includes(q);

      return catMatch && searchMatch;
    });
  }, [channels, selectedCategory, searchQuery, favorites]);

  const safeIndex =
    filteredChannels.length === 0
      ? 0
      : Math.min(activeIndex, filteredChannels.length - 1);

  const activeChannel = filteredChannels[safeIndex] || channels[0];

  // Dynamische Afleveringen / Terugkijken per actieve zender
  const channelEpisodes = useMemo(() => {
    const base = activeChannel;
    return [
      {
        id: `${base.id}-s02e01`,
        code: 'S02E01',
        title: `${base.currentProgram.title.split(':')[0]}: De Start`,
        duration: '52 min',
        durationSec: 3120,
        progress: base.currentProgram.progress,
        desc: base.currentProgram.subtitle,
        stillUrl: base.stillUrl,
        channelId: base.id,
        channelName: base.name,
      },
      {
        id: `${base.id}-s02e02`,
        code: 'S02E02',
        title: base.nextProgram.title,
        duration: '48 min',
        durationSec: 2880,
        progress: 24,
        desc: `Direct vervolg op ${base.name} met nieuwe wendingen en diepgaande beelden in ${qualityMode}.`,
        stillUrl: base.stillUrl,
        channelId: base.id,
        channelName: base.name,
      },
      {
        id: `${base.id}-s02e03`,
        code: 'S02E03',
        title: base.laterProgram.title,
        duration: '55 min',
        durationSec: 3300,
        progress: 0,
        desc: `Exclusieve aflevering om terug te kijken wanneer het jou uitkomt op ${base.name}.`,
        stillUrl: base.stillUrl,
        channelId: base.id,
        channelName: base.name,
      },
    ];
  }, [activeChannel, qualityMode]);

  // Korte toast feedback
  const showToast = useCallback((msg) => {
    setToast(msg);
  }, []);

  useEffect(() => {
    if (!toast) return;
    const t = setTimeout(() => setToast(null), 2200);
    return () => clearTimeout(t);
  }, [toast]);

  // Live tijdcode teller wanneer stream speelt
  useEffect(() => {
    if (!isPlaying || isSleeping) return;
    const interval = setInterval(() => {
      setLiveSeconds((s) => s + 1);
    }, 1000 / playbackRate);
    return () => clearInterval(interval);
  }, [isPlaying, isSleeping, playbackRate]);

  // Focus op zoekinput wanneer geopend
  useEffect(() => {
    if (isSearchOpen) {
      setTimeout(() => searchInputRef.current?.focus(), 60);
    }
  }, [isSearchOpen]);

  // Update settings helper
  const updateSetting = useCallback((key, value) => {
    setSettings((prev) => ({ ...prev, [key]: value }));
  }, []);

  // Markeer aflevering als gekeken / niet gekeken
  const toggleWatchedEpisode = useCallback(
    (episodeId, e) => {
      if (e) e.stopPropagation();
      setWatchedEpisodes((prev) => {
        const exists = prev.includes(episodeId);
        showToast(exists ? 'Gemarkeerd als niet gekeken' : 'Gemarkeerd als gekeken');
        return exists ? prev.filter((id) => id !== episodeId) : [...prev, episodeId];
      });
    },
    [showToast]
  );

  // Beoordeling opslaan (sterren + like/dislike)
  const setChannelRating = useCallback(
    (channelId, patch) => {
      setRatings((prev) => ({
        ...prev,
        [channelId]: { ...(prev[channelId] || {}), ...patch },
      }));
      showToast('Beoordeling opgeslagen');
    },
    [showToast]
  );

  // Zappen door de carrousel
  const goToIndex = useCallback(
    (newIndex) => {
      if (filteredChannels.length === 0) return;
      const wrapped =
        ((newIndex % filteredChannels.length) + filteredChannels.length) %
        filteredChannels.length;
      setActiveIndex(wrapped);
      setIsPlaying(settings.autoPlayCarousel);
      setTimeshiftOffset(0);
      setPlaybackRate(1);
      setShowUpNext(true);
      setLiveSeconds(Math.floor(120 + Math.random() * 1800));
    },
    [filteredChannels.length, settings.autoPlayCarousel]
  );

  const goToChannelById = useCallback(
    (channelId) => {
      const idxInFiltered = filteredChannels.findIndex((c) => c.id === channelId);
      if (idxInFiltered >= 0) {
        goToIndex(idxInFiltered);
      } else {
        setSelectedCategory('Alles');
        setSearchQuery('');
        const fullIdx = channels.findIndex((c) => c.id === channelId);
        if (fullIdx >= 0) {
          setActiveIndex(fullIdx);
          setIsPlaying(settings.autoPlayCarousel);
          setTimeshiftOffset(0);
          setPlaybackRate(1);
          setShowUpNext(true);
        }
      }
    },
    [filteredChannels, channels, goToIndex, settings.autoPlayCarousel]
  );

  const zapNext = useCallback(() => goToIndex(safeIndex + 1), [goToIndex, safeIndex]);
  const zapPrev = useCallback(() => goToIndex(safeIndex - 1), [goToIndex, safeIndex]);

  // Timeshift -10s / +10s (alleen voor on-demand / afleveringen)
  const seekRelative = useCallback(
    (delta) => {
      if (isLiveMode) {
        showToast('Niet beschikbaar bij live uitzending');
        return;
      }
      setTimeshiftOffset((prev) => {
        const next = Math.min(0, Math.max(-3600, prev + delta));
        if (next === 0) setPlaybackRate(1);
        showToast(next === 0 ? 'Einde van buffer' : `Spoel ${delta > 0 ? 'vooruit' : 'terug'} (${formatTimecode(Math.abs(next))})`);
        return next;
      });
    },
    [isLiveMode, showToast]
  );

  // Bron / IPTV-stream wisselen
  const switchSource = useCallback(
    (source) => {
      setSelectedSourceId(source.id);
      setQualityMode(source.quality);
      setIsSourcePopoverOpen(false);
      showToast(`Bron gewisseld: ${source.label} (${source.quality})`);
    },
    [showToast]
  );

  // Favoriet togglen
  const toggleFavorite = useCallback(
    (id, e) => {
      if (e) e.stopPropagation();
      setFavorites((prev) => {
        const exists = prev.includes(id);
        showToast(exists ? 'Verwijderd uit favorieten' : 'Toegevoegd aan favorieten');
        return exists ? prev.filter((item) => item !== id) : [...prev, id];
      });
    },
    [showToast]
  );

  // Programma markeren / herinnering
  const toggleReminder = useCallback(
    (channel, program, e) => {
      if (e) e.stopPropagation();
      const remId = `${channel.id}-${program.title}`;
      setReminders((prev) => {
        const exists = prev.some((r) => r.id === remId);
        if (exists) {
          showToast('Herinnering verwijderd');
          return prev.filter((r) => r.id !== remId);
        }
        showToast(`Gemarkeerd: ${program.title} (${program.start})`);
        return [
          ...prev,
          {
            id: remId,
            channelId: channel.id,
            channelName: channel.name,
            title: program.title,
            start: program.start,
          },
        ];
      });
    },
    [showToast]
  );

  // Demo: trigger herinnering-melding
  const triggerDemoReminder = useCallback(() => {
    const target = reminders[0] || {
      channelId: 'cinema-premier',
      channelName: 'Cinema Premier',
      title: 'De Laatste Reiziger',
      start: '22:15',
    };
    setReminderAlert(target);
  }, [reminders]);

  // Wissel theme snel
  const cycleTheme = useCallback(() => {
    const keys = Object.keys(THEMES);
    const nextKey = keys[(keys.indexOf(themeId) + 1) % keys.length];
    setThemeId(nextKey);
    showToast(`Thema: ${THEMES[nextKey].name}`);
  }, [themeId, showToast]);

  // Fullscreen focus modus
  const toggleFullscreenMode = useCallback(() => {
    setIsFocusFullscreen((prev) => {
      const next = !prev;
      if (next) {
        setCinemaControlsVisible(false);
        setCinemaHintVisible(true);
        clearTimeout(cinemaHintTimerRef.current);
        cinemaHintTimerRef.current = setTimeout(() => setCinemaHintVisible(false), 1800);
      } else {
        setCinemaControlsVisible(false);
        setCinemaHintVisible(false);
        setActiveEpisode(null);
        clearTimeout(cinemaHideTimerRef.current);
      }
      return next;
    });
  }, []);

  // Start specifieke aflevering of live uitzending in 100% Zero-UI Volledig Scherm
  const startCinemaMode = useCallback((episode = null, e = null) => {
    if (e) e.stopPropagation();
    setActiveEpisode(episode);
    setIsPlaying(true);
    setIsFocusFullscreen(true);
    setIsEpgOpen(false);
    setIsSettingsOpen(false);
    setCinemaControlsVisible(false);
    setCinemaHintVisible(true);
    clearTimeout(cinemaHintTimerRef.current);
    clearTimeout(cinemaHideTimerRef.current);
    cinemaHintTimerRef.current = setTimeout(() => setCinemaHintVisible(false), 1800);
  }, []);

  // Auto-hide timer voor Zero-UI controls (4 seconden)
  const resetCinemaHideTimer = useCallback(() => {
    clearTimeout(cinemaHideTimerRef.current);
    cinemaHideTimerRef.current = setTimeout(() => {
      setCinemaControlsVisible(false);
    }, 4000);
  }, []);

  // Klik ergens in volledig scherm om controls te tonen/verbergen
  const handleCinemaSurfaceClick = useCallback(() => {
    setCinemaHintVisible(false);
    setCinemaControlsVisible((prev) => {
      const next = !prev;
      if (next) {
        resetCinemaHideTimer();
      } else {
        clearTimeout(cinemaHideTimerRef.current);
      }
      return next;
    });
  }, [resetCinemaHideTimer]);

  // Opruimen van timers
  useEffect(() => {
    return () => {
      clearTimeout(cinemaHideTimerRef.current);
      clearTimeout(cinemaHintTimerRef.current);
    };
  }, []);

  // Volgende aflevering starten vanuit volledig scherm
  const playNextEpisode = useCallback(
    (e) => {
      if (e) e.stopPropagation();
      if (!channelEpisodes.length) return;
      const curIdx = activeEpisode
        ? channelEpisodes.findIndex((ep) => ep.id === activeEpisode.id)
        : 0;
      const nextEp = channelEpisodes[(curIdx + 1) % channelEpisodes.length];
      setActiveEpisode(nextEp);
      setTimeshiftOffset(0);
      setIsPlaying(true);
      showToast(`Nu bezig: ${nextEp.code} • ${nextEp.title}`);
      resetCinemaHideTimer();
    },
    [channelEpisodes, activeEpisode, showToast, resetCinemaHideTimer]
  );

  // Ondertiteling snel aan/uit
  const toggleCcQuick = useCallback(() => {
    if (settings.subtitleLang === 'Uit') {
      updateSetting('subtitleLang', 'Nederlands');
      showToast('Ondertiteling: Nederlands');
    } else {
      updateSetting('subtitleLang', 'Uit');
      showToast('Ondertiteling uit');
    }
  }, [settings.subtitleLang, updateSetting, showToast]);

  // Toetsenbord-ondersteuning
  useEffect(() => {
    const onKeyDown = (e) => {
      if (e.target.tagName === 'INPUT' || e.target.tagName === 'TEXTAREA') {
        if (e.key === 'Escape') {
          setIsSearchOpen(false);
          setSearchQuery('');
        }
        return;
      }

      if (e.key === 'ArrowRight') {
        e.preventDefault();
        if (isFocusFullscreen) {
          seekRelative(10);
          resetCinemaHideTimer();
        } else {
          zapNext();
        }
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        if (isFocusFullscreen) {
          seekRelative(-10);
          resetCinemaHideTimer();
        } else {
          zapPrev();
        }
      } else if (e.code === 'Space') {
        e.preventDefault();
        setIsPlaying((p) => {
          showToast(p ? 'Gepauzeerd' : 'Afspelen');
          return !p;
        });
      } else if (e.key === 'Enter') {
        e.preventDefault();
        if (!isEpgOpen && !isSettingsOpen && !isSearchOpen && !isFocusFullscreen) {
          startCinemaMode(null);
        }
      } else if (e.key.toLowerCase() === 'm') {
        e.preventDefault();
        setIsMuted((m) => {
          showToast(m ? 'Geluid aan' : 'Geluid gedempt');
          return !m;
        });
      } else if (e.key.toLowerCase() === 'g') {
        e.preventDefault();
        setIsEpgOpen((o) => !o);
        setIsSettingsOpen(false);
      } else if (e.key.toLowerCase() === 's') {
        e.preventDefault();
        setIsSettingsOpen((o) => !o);
        setIsEpgOpen(false);
      } else if (e.key.toLowerCase() === 'i') {
        e.preventDefault();
        setInfoChannel((prev) => (prev ? null : activeChannel));
      } else if (e.key.toLowerCase() === 'c') {
        e.preventDefault();
        toggleCcQuick();
      } else if (e.key.toLowerCase() === 'f') {
        e.preventDefault();
        toggleFullscreenMode();
      } else if (e.key === 'Escape') {
        setIsEpgOpen(false);
        setIsSettingsOpen(false);
        setInfoChannel(null);
        setIsSearchOpen(false);
        setIsCcPopoverOpen(false);
        setIsSleepPopoverOpen(false);
        setIsSourcePopoverOpen(false);
        setIsCategoryDropdownOpen(false);
        setIsFocusFullscreen(false);
      }
    };

    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [
    zapNext,
    zapPrev,
    seekRelative,
    isFocusFullscreen,
    resetCinemaHideTimer,
    toggleFullscreenMode,
    toggleCcQuick,
    startCinemaMode,
    activeChannel,
    isEpgOpen,
    isSettingsOpen,
    isSearchOpen,
    showToast,
  ]);

  // 3D Carrousel transformatie
  const getCarouselTransform = (idx) => {
    const len = filteredChannels.length;
    if (len === 0) return { offset: 0, absOffset: 0 };
    let diff = idx - safeIndex;
    if (diff > len / 2) diff -= len;
    if (diff < -len / 2) diff += len;
    return { offset: diff, absOffset: Math.abs(diff) };
  };

  const isCurrentFav = favorites.includes(activeChannel.id);
  const subtitleSizeClass =
    settings.subtitleSize === 'Klein'
      ? 'text-xs'
      : settings.subtitleSize === 'Groot'
      ? 'text-base sm:text-lg'
      : 'text-sm';

  const subtitleText =
    settings.subtitleLang === 'Engels'
      ? `“Welcome back to the live broadcast on ${activeChannel.name}.”`
      : `“Welkom terug bij de live-uitzending van ${activeChannel.name}.”`;

  return (
    <div
      className="relative w-full h-screen text-white overflow-hidden select-none font-sans flex flex-col transition-colors duration-700"
      style={{
        backgroundColor: theme.bg,
        '--vibe-accent': theme.accent,
        '--vibe-glow': theme.glow,
      }}
    >
      {/* Custom CSS Animaties */}
      <style>{`
        @keyframes kenburns {
          0% { transform: scale(1.0) translate(0%, 0%); }
          50% { transform: scale(1.12) translate(-1.5%, -1%); }
          100% { transform: scale(1.04) translate(1%, 0.5%); }
        }
        .animate-kenburns {
          animation: kenburns 18s ease-in-out infinite alternate;
        }
        @keyframes eqBar {
          0% { transform: scaleY(0.25); }
          100% { transform: scaleY(1); }
        }
        .no-scrollbar::-webkit-scrollbar { display: none; }
        .no-scrollbar { -ms-overflow-style: none; scrollbar-width: none; }
      `}</style>

      {/* --- 1. DYNAMISCHE AMBIENT BACKDROP --- */}
      <div className="absolute inset-0 z-0 overflow-hidden pointer-events-none">
        <div
          className={`w-full h-full transition-all duration-1000 ${
            isFocusFullscreen ? 'opacity-95 scale-100' : 'opacity-45 scale-105 blur-[2px]'
          }`}
        >
          <ProgramStillImage
            key={activeChannel.id + '-bg'}
            src={activeChannel.stillUrl}
            alt={activeChannel.currentProgram.title}
            fallbackGradient={activeChannel.fallbackGradient}
            isPlaying={isPlaying && !isSleeping}
            isActive={true}
          />
        </div>

        {/* Theme & zender ambient glow */}
        <div
          className="absolute inset-0 transition-all duration-700"
          style={{
            opacity: settings.glowIntensity / 100,
            background: `radial-gradient(circle at 50% 42%, ${theme.glow} 0%, transparent 60%)`,
          }}
        />

        <div
          className={`absolute inset-0 transition-all duration-700 ${
            isFocusFullscreen
              ? 'bg-gradient-to-t from-black/95 via-transparent to-black/75'
              : 'bg-gradient-to-t from-black/95 via-black/60 to-black/85'
          }`}
        />
      </div>

      {/* TOAST FEEDBACK */}
      <div
        className={`fixed top-20 left-1/2 -translate-x-1/2 z-50 transition-all duration-300 pointer-events-none ${
          toast ? 'opacity-100 translate-y-0' : 'opacity-0 -translate-y-2'
        }`}
      >
        <div className="px-4 py-1.5 rounded-full bg-black/80 backdrop-blur-xl border border-white/15 shadow-2xl text-xs font-medium text-white flex items-center gap-2">
          <span
            className="w-2 h-2 rounded-full animate-pulse"
            style={{ backgroundColor: theme.accent }}
          />
          {toast}
        </div>
      </div>

      {/* HERINNERING / OVERSCHAKEL TOAST */}
      {reminderAlert && (
        <div className="fixed top-20 right-5 z-50 w-80 max-w-[calc(100vw-2.5rem)] p-4 rounded-2xl bg-black/90 backdrop-blur-2xl border shadow-2xl animate-pulse-once"
             style={{ borderColor: theme.border, boxShadow: `0 20px 50px rgba(0,0,0,0.85), 0 0 30px ${theme.glow}` }}>
          <div className="flex items-start gap-3">
            <div
              className="w-9 h-9 rounded-xl flex items-center justify-center shrink-0"
              style={{ backgroundColor: `${theme.accent}25`, color: theme.accent }}
            >
              <BellRing className="w-4 h-4" />
            </div>
            <div className="flex-1 min-w-0">
              <p className="text-[10px] font-bold uppercase tracking-wider" style={{ color: theme.accent }}>
                Start om {reminderAlert.start}
              </p>
              <p className="text-sm font-bold text-white truncate">{reminderAlert.title}</p>
              <p className="text-xs text-white/55 truncate">{reminderAlert.channelName}</p>
              <div className="flex items-center gap-2 mt-3">
                <button
                  onClick={() => {
                    goToChannelById(reminderAlert.channelId);
                    setReminderAlert(null);
                  }}
                  className="px-3 py-1.5 rounded-lg text-[11px] font-bold text-white cursor-pointer"
                  style={{ backgroundColor: theme.accent }}
                >
                  Schakel over
                </button>
                <button
                  onClick={() => setReminderAlert(null)}
                  className="px-3 py-1.5 rounded-lg text-[11px] font-medium bg-white/10 text-white/80 hover:bg-white/20 cursor-pointer"
                >
                  Negeer
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* --- 2. MINIMALISTISCHE HEADER (ANDROID TV STIJL) --- */}
      <header className="relative z-40 px-4 sm:px-8 pt-4 pb-2 flex items-center justify-between gap-4 shrink-0">
        {/* Links: VibeTV Logo */}
        <div className="flex items-center gap-2.5 shrink-0">
          <div
            className="w-8 h-8 rounded-xl flex items-center justify-center shadow-lg"
            style={{ backgroundColor: theme.accent, boxShadow: `0 0 20px ${theme.glow}` }}
          >
            <Tv className="w-4 h-4 text-white" />
          </div>
          <span className="text-base font-extrabold tracking-tight text-white">
            Vibe<span style={{ color: theme.accent }}>TV</span>
          </span>
        </div>

        {/* Categorie-dropdown bovenin (Android TV stijl) */}
        <div className="relative flex items-center gap-2">
          <button
            onClick={() => {
              setIsCategoryDropdownOpen((o) => !o);
              setIsSettingsOpen(false);
              setIsEpgOpen(false);
            }}
            className="flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-white/[0.06] hover:bg-white/[0.12] border border-white/10 backdrop-blur-xl text-xs font-semibold text-white transition cursor-pointer"
          >
            <span>{selectedCategory}</span>
            <ChevronDown
              className={`w-3.5 h-3.5 text-white/60 transition-transform duration-200 ${
                isCategoryDropdownOpen ? 'rotate-180' : ''
              }`}
            />
          </button>

          {isCategoryDropdownOpen && (
            <>
              <div
                onClick={() => setIsCategoryDropdownOpen(false)}
                className="fixed inset-0 z-40"
              />
              <div
                className="absolute top-11 left-1/2 -translate-x-1/2 z-50 w-52 p-2 rounded-2xl border border-white/15 shadow-2xl backdrop-blur-2xl space-y-0.5"
                style={{ backgroundColor: theme.surface }}
              >
                {CATEGORIES.map((cat) => {
                  const Icon = cat.icon;
                  const active = selectedCategory === cat.id;
                  return (
                    <button
                      key={cat.id}
                      onClick={() => {
                        setSelectedCategory(cat.id);
                        setActiveIndex(0);
                        setIsCategoryDropdownOpen(false);
                      }}
                      className={`w-full flex items-center justify-between gap-2.5 px-3 py-2 rounded-xl text-xs font-medium transition cursor-pointer ${
                        active
                          ? 'text-white'
                          : 'text-white/70 hover:text-white hover:bg-white/10'
                      }`}
                      style={active ? { backgroundColor: theme.accent } : undefined}
                    >
                      <span className="flex items-center gap-2">
                        <Icon className="w-3.5 h-3.5" />
                        {cat.label}
                      </span>
                      {active && <Check className="w-3.5 h-3.5" />}
                    </button>
                  );
                })}
              </div>
            </>
          )}

          {sleepMinutesLeft && (
            <span className="hidden sm:flex items-center gap-1 text-xs font-medium ml-1" style={{ color: theme.accent }}>
              <Moon className="w-3 h-3" />
              {sleepMinutesLeft === 'end' ? 'Einde prog.' : `${sleepMinutesLeft}m`}
            </span>
          )}
        </div>

        {/* Rechts: Zoeken, Thema, Instellingen */}
        <div className="flex items-center gap-1.5 shrink-0">
          {isSearchOpen ? (
            <div className="flex items-center gap-2 px-3 py-1.5 rounded-full bg-black/60 backdrop-blur-xl border border-white/20 w-40 sm:w-52">
              <Search className="w-3.5 h-3.5 text-white/60 shrink-0" />
              <input
                ref={searchInputRef}
                type="text"
                value={searchQuery}
                onChange={(e) => {
                  setSearchQuery(e.target.value);
                  setActiveIndex(0);
                }}
                placeholder="Zoek..."
                className="w-full bg-transparent text-xs text-white placeholder-white/40 focus:outline-none"
              />
              <button
                onClick={() => {
                  setIsSearchOpen(false);
                  setSearchQuery('');
                }}
                className="text-white/50 hover:text-white cursor-pointer"
              >
                <X className="w-3.5 h-3.5" />
              </button>
            </div>
          ) : (
            <button
              onClick={() => setIsSearchOpen(true)}
              title="Zoeken"
              className="p-2.5 rounded-full hover:bg-white/10 text-white/70 hover:text-white transition cursor-pointer"
            >
              <Search className="w-4 h-4" />
            </button>
          )}

          <button
            onClick={cycleTheme}
            title="Wissel kleurthema"
            className="p-2.5 rounded-full hover:bg-white/10 text-white/70 hover:text-white transition cursor-pointer"
          >
            <Palette className="w-4 h-4" />
          </button>

          <button
            onClick={() => {
              setIsSettingsOpen((o) => !o);
              setIsEpgOpen(false);
            }}
            title="Instellingen (S)"
            className={`p-2.5 rounded-full transition cursor-pointer ${
              isSettingsOpen
                ? 'text-white'
                : 'hover:bg-white/10 text-white/70 hover:text-white'
            }`}
            style={
              isSettingsOpen
                ? { backgroundColor: theme.accent, boxShadow: `0 0 18px ${theme.glow}` }
                : undefined
            }
          >
            <Settings className="w-4 h-4" />
          </button>
        </div>
      </header>

      {/* --- 3. CENTRALE STAGE: CARROUSEL OF FULLSCREEN FOCUS --- */}
      <main className="relative z-20 flex-1 flex flex-col justify-between min-h-0 px-4 sm:px-8 pb-4">
        {/* Programma-kop */}
        <div
          className={`flex flex-col items-center text-center transition-all duration-700 ${
            isFocusFullscreen ? 'mt-auto mb-4 max-w-2xl mx-auto' : 'mt-1 sm:mt-2 mb-1'
          }`}
        >
          <div className="inline-flex items-center gap-2 mb-2 px-3 py-1 rounded-full bg-white/[0.06] backdrop-blur-xl border border-white/10">
            <span className="flex items-center gap-1.5 text-[10px] font-bold tracking-widest uppercase text-red-400">
              <span className="w-1.5 h-1.5 rounded-full bg-red-500 animate-pulse" />
              {timeshiftOffset < 0 ? `-${formatTimecode(Math.abs(timeshiftOffset))}` : 'Live'}
            </span>
            <span className="w-px h-3 bg-white/15" />
            <span className="text-[11px] font-semibold text-white/85">{activeChannel.name}</span>
            <span className="w-px h-3 bg-white/15" />
            <span className="text-[10px] font-bold tracking-wider uppercase" style={{ color: theme.accent }}>
              {qualityMode}
            </span>
          </div>

          <h1
            className={`font-extrabold tracking-tight text-white drop-shadow-2xl transition-all duration-500 ${
              isFocusFullscreen ? 'text-3xl sm:text-5xl' : 'text-2xl sm:text-3xl lg:text-4xl'
            }`}
          >
            {activeChannel.currentProgram.title}
          </h1>

          <p className="mt-1 text-xs sm:text-sm text-white/70 max-w-xl line-clamp-2">
            {activeChannel.currentProgram.subtitle}
          </p>

          {/* Live Ondertiteling in Focus-modus */}
          {ccEnabled && isFocusFullscreen && (
            <div
              className={`mt-4 px-4 py-1.5 rounded-lg border border-white/10 font-medium text-white shadow-xl ${subtitleSizeClass} ${
                settings.subtitleBg === 'Donker' ? 'bg-black/80' : 'bg-black/25 backdrop-blur-sm'
              }`}
            >
              {subtitleText}
            </div>
          )}
        </div>

        {/* --- 3D CARROUSEL MET 16:9 PROGRAMMA-STILLS --- */}
        {filteredChannels.length === 0 ? (
          <div className="my-auto mx-auto max-w-md px-6 py-10 rounded-3xl bg-white/[0.04] border border-white/10 backdrop-blur-xl text-center">
            <Tv className="w-10 h-10 text-white/30 mx-auto mb-3" />
            <p className="text-sm font-medium text-white/80">Geen zenders gevonden.</p>
            <button
              onClick={() => {
                setSelectedCategory('Alles');
                setSearchQuery('');
              }}
              className="mt-4 px-4 py-2 rounded-full bg-white/10 hover:bg-white/20 text-xs font-medium text-white transition cursor-pointer"
            >
              Toon alle zenders
            </button>
          </div>
        ) : (
          <div
            className={`relative w-full flex items-center justify-center transition-all duration-700 ${
              isFocusFullscreen ? 'h-24 mb-2' : 'flex-1 min-h-[240px] max-h-[390px] my-auto'
            }`}
          >
            <button
              onClick={zapPrev}
              title="Vorige zender (←)"
              className={`absolute left-1 sm:left-4 z-40 rounded-full bg-black/55 hover:bg-black/85 backdrop-blur-xl border border-white/15 text-white/85 hover:text-white transition-all active:scale-90 cursor-pointer flex items-center justify-center shadow-2xl ${
                isFocusFullscreen ? 'w-9 h-9' : 'w-11 h-11 sm:w-12 sm:h-12'
              }`}
            >
              <ChevronLeft className={isFocusFullscreen ? 'w-5 h-5' : 'w-6 h-6'} />
            </button>

            {isFocusFullscreen ? (
              <div className="flex items-center gap-2.5 overflow-x-auto no-scrollbar px-14 py-2 max-w-4xl mx-auto">
                {filteredChannels.map((ch, idx) => {
                  const isActive = idx === safeIndex;
                  return (
                    <button
                      key={ch.id}
                      onClick={() => goToIndex(idx)}
                      className={`relative flex-shrink-0 w-32 sm:w-40 aspect-video rounded-xl overflow-hidden border transition-all duration-300 cursor-pointer ${
                        isActive ? 'scale-105 opacity-100 border-white/80' : 'opacity-50 hover:opacity-85 border-white/15'
                      }`}
                    >
                      <ProgramStillImage
                        src={ch.stillUrl}
                        alt={ch.name}
                        fallbackGradient={ch.fallbackGradient}
                        isPlaying={isActive && isPlaying}
                        isActive={isActive}
                      />
                      <div className="absolute inset-0 bg-gradient-to-t from-black/90 via-black/20 to-transparent" />
                      <div className="absolute bottom-1.5 left-2 right-2 flex items-center justify-between">
                        <span className="text-[10px] font-bold text-white truncate">{ch.name}</span>
                        {isActive && <span className="w-1.5 h-1.5 rounded-full bg-red-500 animate-pulse shrink-0" />}
                      </div>
                    </button>
                  );
                })}
              </div>
            ) : (
              <div className="relative w-full h-full flex items-center justify-center perspective-[1400px]">
                {filteredChannels.map((ch, idx) => {
                  const { offset, absOffset } = getCarouselTransform(idx);
                  if (absOffset > 2) return null;

                  const isActive = offset === 0;
                  const isFav = favorites.includes(ch.id);
                  const translateX = offset * 62;
                  const scale = isActive ? 1.07 : absOffset === 1 ? 0.78 : 0.58;
                  const opacity = isActive ? 1 : absOffset === 1 ? 0.58 : 0.25;
                  const rotateY = offset * -14;
                  const zIndex = 30 - absOffset * 10;

                  return (
                    <div
                      key={ch.id}
                      onClick={() => (isActive ? startCinemaMode(null) : goToIndex(idx))}
                      style={{
                        transform: `translateX(${translateX}%) scale(${scale}) rotateY(${rotateY}deg)`,
                        opacity,
                        zIndex,
                        boxShadow: isActive
                          ? `0 25px 70px -15px rgba(0,0,0,0.9), 0 0 45px ${theme.glow}`
                          : '0 15px 35px rgba(0,0,0,0.65)',
                        transition: 'all 620ms cubic-bezier(0.22, 1, 0.36, 1)',
                        borderColor: isActive ? theme.accent : 'rgba(255,255,255,0.12)',
                      }}
                      className={`absolute w-[82%] sm:w-[60%] md:w-[50%] lg:w-[44%] max-w-[660px] aspect-video rounded-3xl overflow-hidden border bg-[#0a0a10] cursor-pointer group ${
                        isActive ? 'ring-1 ring-white/25' : 'hover:opacity-85'
                      }`}
                    >
                      <ProgramStillImage
                        src={ch.stillUrl}
                        alt={ch.currentProgram.title}
                        fallbackGradient={ch.fallbackGradient}
                        isPlaying={isPlaying}
                        isActive={isActive}
                      />

                      <div className="absolute inset-0 bg-gradient-to-t from-black/95 via-black/25 to-black/45 pointer-events-none" />

                      {/* Bovenbalk kaart */}
                      <div className="absolute top-3 left-3 right-3 sm:top-4 sm:left-4 sm:right-4 flex items-center justify-between gap-2">
                        <div className="flex items-center gap-2">
                          {isActive ? (
                            <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-red-600/90 backdrop-blur-md text-[10px] font-bold tracking-wider uppercase text-white shadow-lg">
                              <span className="w-1.5 h-1.5 rounded-full bg-white animate-pulse" />
                              LIVE • {qualityMode}
                            </span>
                          ) : (
                            <span className="px-2.5 py-1 rounded-full bg-black/55 backdrop-blur-md border border-white/15 text-[10px] font-bold text-white/80">
                              CH {ch.number}
                            </span>
                          )}

                          {isActive && isPlaying && (
                            <div className="hidden sm:flex items-center gap-2 px-2.5 py-1 rounded-full bg-black/55 backdrop-blur-md border border-white/10">
                              <div className="flex items-end gap-[2px] h-2.5">
                                {[0, 1, 2, 3].map((bar) => (
                                  <span
                                    key={bar}
                                    className="w-[2.5px] h-full rounded-full origin-bottom"
                                    style={{
                                      backgroundColor: theme.accent,
                                      animation: `eqBar ${0.45 + bar * 0.14}s ease-in-out infinite alternate`,
                                    }}
                                  />
                                ))}
                              </div>
                              <span className="text-[10px] font-mono text-white/85">
                                {formatTimecode(liveSeconds + timeshiftOffset)}
                              </span>
                            </div>
                          )}
                        </div>

                        <button
                          onClick={(e) => toggleFavorite(ch.id, e)}
                          className="p-2 rounded-full bg-black/45 hover:bg-black/75 backdrop-blur-md border border-white/10 transition cursor-pointer"
                        >
                          <Heart
                            className={`w-4 h-4 transition-all ${
                              isFav ? 'fill-pink-500 text-pink-500 scale-110' : 'text-white/75 hover:text-white'
                            }`}
                          />
                        </button>
                      </div>

                      {/* Ondertiteling over actieve carrousel-kaart */}
                      {isActive && ccEnabled && (
                        <div className="absolute bottom-20 left-4 right-4 flex justify-center pointer-events-none">
                          <span
                            className={`px-3 py-1 rounded-lg border border-white/10 font-medium text-white shadow-lg ${subtitleSizeClass} ${
                              settings.subtitleBg === 'Donker' ? 'bg-black/80' : 'bg-black/30 backdrop-blur-sm'
                            }`}
                          >
                            {subtitleText}
                          </span>
                        </div>
                      )}

                      {/* Subtiele OK-hint op de actieve carrousel-kaart */}
                      {isActive && (
                        <div className="absolute inset-0 flex items-center justify-center pointer-events-none">
                          <button
                            onClick={(e) => startCinemaMode(null, e)}
                            className="pointer-events-auto flex items-center gap-2 px-5 py-2.5 rounded-full text-xs sm:text-sm font-bold text-white shadow-2xl border border-white/25 backdrop-blur-md transition-all duration-300 opacity-0 group-hover:opacity-100 hover:scale-105 cursor-pointer"
                            style={{
                              backgroundColor: theme.accent,
                              boxShadow: `0 10px 35px ${theme.glow}`,
                            }}
                          >
                            <Play className="w-4 h-4 fill-current" />
                            OK • Volledig scherm
                          </button>
                        </div>
                      )}

                      {/* Onderbalk kaart */}
                      <div className="absolute bottom-0 left-0 right-0 p-3.5 sm:p-5">
                        <div className="flex items-end justify-between gap-3 mb-2">
                          <div className="min-w-0 text-left">
                            <p
                              className="text-[11px] font-bold uppercase tracking-wider mb-0.5"
                              style={{ color: theme.accent }}
                            >
                              CH {ch.number} • {ch.name}
                            </p>
                            <h3 className="text-sm sm:text-lg font-bold text-white truncate">
                              {ch.currentProgram.title}
                            </h3>
                          </div>
                          <div className="text-right shrink-0">
                            <span className="text-[11px] font-medium text-white/75 block">
                              {ch.currentProgram.start} – {ch.currentProgram.end}
                            </span>
                            <span className="text-[10px] text-white/45 hidden sm:block">
                              Straks: {ch.nextProgram.title}
                            </span>
                          </div>
                        </div>

                        <div className="w-full h-1.5 rounded-full bg-white/15 overflow-hidden">
                          <div
                            className="h-full rounded-full transition-all duration-700"
                            style={{
                              width: `${ch.currentProgram.progress}%`,
                              backgroundColor: theme.accent,
                              boxShadow: `0 0 12px ${theme.accent}`,
                            }}
                          />
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}

            <button
              onClick={zapNext}
              title="Volgende zender (→)"
              className={`absolute right-1 sm:right-4 z-40 rounded-full bg-black/55 hover:bg-black/85 backdrop-blur-xl border border-white/15 text-white/85 hover:text-white transition-all active:scale-90 cursor-pointer flex items-center justify-center shadow-2xl ${
                isFocusFullscreen ? 'w-9 h-9' : 'w-11 h-11 sm:w-12 sm:h-12'
              }`}
            >
              <ChevronRight className={isFocusFullscreen ? 'w-5 h-5' : 'w-6 h-6'} />
            </button>
          </div>
        )}

        {/* --- 3B. AFLEVERINGEN / TERUGKIJKEN RIJ --- */}
        {!isFocusFullscreen && (
          <section className="w-full max-w-5xl mx-auto mb-2 px-1 shrink-0">
            <div className="flex items-center justify-between mb-1.5">
              <div className="flex items-center gap-2">
                <Film className="w-3.5 h-3.5" style={{ color: theme.accent }} />
                <h2 className="text-[11px] font-bold uppercase tracking-wider text-white/80">
                  Afleveringen & Terugkijken • {activeChannel.name}
                </h2>
              </div>
              <button
                onClick={() => setInfoChannel(activeChannel)}
                className="text-[11px] font-medium text-white/55 hover:text-white transition cursor-pointer"
              >
                Alle seizoenen & info
              </button>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
              {channelEpisodes.map((ep) => {
                const isWatched = watchedEpisodes.includes(ep.id);
                return (
                <button
                  key={ep.id}
                  onClick={() => startCinemaMode(ep)}
                  className="group flex items-center gap-3 p-2 rounded-2xl bg-white/[0.04] hover:bg-white/[0.09] border border-white/10 hover:border-white/25 backdrop-blur-xl text-left transition cursor-pointer"
                >
                  <div className="relative w-20 aspect-video rounded-xl overflow-hidden shrink-0 border border-white/10">
                    <ProgramStillImage
                      src={ep.stillUrl}
                      alt={ep.title}
                      fallbackGradient={activeChannel.fallbackGradient}
                      isPlaying={false}
                      isActive={false}
                    />
                    <div className="absolute inset-0 bg-black/35 group-hover:bg-black/15 flex items-center justify-center transition">
                      <span
                        className="w-6 h-6 rounded-full flex items-center justify-center text-white shadow-lg"
                        style={{ backgroundColor: theme.accent }}
                      >
                        <Play className="w-3 h-3 fill-current ml-0.5" />
                      </span>
                    </div>
                    {isWatched && (
                      <span className="absolute top-1 right-1 px-1 py-0.5 rounded bg-emerald-500/90 text-[8px] font-bold text-white flex items-center gap-0.5">
                        <Eye className="w-2.5 h-2.5" />
                      </span>
                    )}
                  </div>
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center justify-between gap-2">
                      <span
                        className="text-[10px] font-bold uppercase tracking-wider"
                        style={{ color: theme.accent }}
                      >
                        {ep.code}
                      </span>
                      <span className="text-[10px] text-white/45">{ep.duration}</span>
                    </div>
                    <p className="text-xs font-bold text-white truncate">{ep.title}</p>
                    <p className="text-[10px] text-white/50 truncate">{ep.desc}</p>
                  </div>
                </button>
              );
              })}
            </div>
          </section>
        )}

        {/* --- 4. UITGEBREIDE ZWEVENDE CONTROLEBALK --- */}
        <footer className="relative z-30 flex flex-col items-center gap-2 shrink-0">
          {/* Timeshift status-balk als je achterloopt */}
          {timeshiftOffset < 0 && (
            <div className="flex items-center gap-3 px-4 py-1 rounded-full bg-black/80 border border-white/15 text-xs">
              <span className="text-amber-400 font-mono">
                Timeshift: -{formatTimecode(Math.abs(timeshiftOffset))}
              </span>
              <button
                onClick={() => {
                  setTimeshiftOffset(0);
                  setPlaybackRate(1);
                  showToast('Terug naar Live');
                }}
                className="px-2.5 py-0.5 rounded-full bg-red-600 text-white text-[10px] font-bold uppercase cursor-pointer"
              >
                Terug naar Live
              </button>
            </div>
          )}

          <div
            className="relative w-full max-w-4xl px-3 sm:px-5 py-2.5 rounded-2xl backdrop-blur-2xl border border-white/10 shadow-[0_16px_50px_rgba(0,0,0,0.75)] flex flex-wrap items-center justify-between gap-2"
            style={{ backgroundColor: theme.surface }}
          >
            {/* Links: -10s, Play/Pause, +10s, Volume */}
            <div className="flex items-center gap-1.5 sm:gap-2">
              <button
                onClick={() => seekRelative(-10)}
                disabled={isLiveMode}
                title={isLiveMode ? 'Niet beschikbaar bij live TV' : '10 sec terug'}
                className={`p-2 rounded-xl transition ${
                  isLiveMode
                    ? 'text-white/25 cursor-not-allowed'
                    : 'hover:bg-white/10 text-white/75 hover:text-white cursor-pointer'
                }`}
              >
                <RotateCcw className="w-4 h-4" />
              </button>

              <button
                onClick={() => {
                  setIsPlaying((p) => !p);
                  showToast(isPlaying ? 'Gepauzeerd' : 'Afspelen');
                }}
                title="Afspelen / Pauzeren (Spatie)"
                className="w-10 h-10 rounded-full text-white flex items-center justify-center transition-all active:scale-95 cursor-pointer shadow-lg"
                style={{ backgroundColor: theme.accent, boxShadow: `0 0 20px ${theme.glow}` }}
              >
                {isPlaying ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4 ml-0.5" />}
              </button>

              <button
                onClick={() => seekRelative(10)}
                disabled={isLiveMode}
                title={isLiveMode ? 'Niet beschikbaar bij live TV' : '10 sec vooruit'}
                className={`p-2 rounded-xl transition ${
                  isLiveMode
                    ? 'text-white/25 cursor-not-allowed'
                    : 'hover:bg-white/10 text-white/75 hover:text-white cursor-pointer'
                }`}
              >
                <RotateCw className="w-4 h-4" />
              </button>

              <div className="hidden sm:flex items-center gap-1.5 ml-1">
                <button
                  onClick={() => setIsMuted((m) => !m)}
                  title="Dempen (M)"
                  className="p-2 rounded-xl hover:bg-white/10 text-white/80 hover:text-white transition cursor-pointer"
                >
                  {isMuted || volume === 0 ? (
                    <VolumeX className="w-4 h-4 text-red-400" />
                  ) : (
                    <Volume2 className="w-4 h-4" />
                  )}
                </button>
                <input
                  type="range"
                  min="0"
                  max="100"
                  value={isMuted ? 0 : volume}
                  onChange={(e) => {
                    const v = Number(e.target.value);
                    setVolume(v);
                    if (v > 0 && isMuted) setIsMuted(false);
                  }}
                  className="w-16 h-1 accent-white cursor-pointer"
                />
              </div>
            </div>

            {/* Rechts: CC Popover, Audio, Snelheid, Kwaliteit, Slaaptimer, PiP, Gids, Fullscreen */}
            <div className="flex items-center gap-1 sm:gap-1.5">
              {/* CC Popover */}
              <div className="relative">
                <button
                  onClick={() => {
                    setIsCcPopoverOpen((o) => !o);
                    setIsSleepPopoverOpen(false);
                  }}
                  title="Ondertiteling (C)"
                  className={`p-2 rounded-xl border transition cursor-pointer ${
                    ccEnabled
                      ? 'bg-white/15 border-white/30 text-white'
                      : 'border-transparent hover:bg-white/10 text-white/65 hover:text-white'
                  }`}
                >
                  <Subtitles className="w-4 h-4" />
                </button>

                {isCcPopoverOpen && (
                  <div className="absolute bottom-12 right-0 w-52 p-3 rounded-2xl bg-black/95 border border-white/15 shadow-2xl space-y-2.5 z-50">
                    <p className="text-[10px] font-bold uppercase tracking-wider text-white/50">Ondertitels</p>
                    <div className="flex gap-1">
                      {['Uit', 'Nederlands', 'Engels'].map((lang) => (
                        <button
                          key={lang}
                          onClick={() => updateSetting('subtitleLang', lang)}
                          className={`flex-1 py-1 rounded-lg text-[10px] font-medium cursor-pointer ${
                            settings.subtitleLang === lang ? 'text-white' : 'bg-white/5 text-white/60'
                          }`}
                          style={settings.subtitleLang === lang ? { backgroundColor: theme.accent } : undefined}
                        >
                          {lang === 'Nederlands' ? 'NL' : lang === 'Engels' ? 'EN' : 'Uit'}
                        </button>
                      ))}
                    </div>
                    <p className="text-[10px] font-bold uppercase tracking-wider text-white/50">Grootte</p>
                    <div className="flex gap-1">
                      {['Klein', 'Normaal', 'Groot'].map((sz) => (
                        <button
                          key={sz}
                          onClick={() => updateSetting('subtitleSize', sz)}
                          className={`flex-1 py-1 rounded-lg text-[10px] font-medium cursor-pointer ${
                            settings.subtitleSize === sz ? 'bg-white/20 text-white' : 'bg-white/5 text-white/60'
                          }`}
                        >
                          {sz}
                        </button>
                      ))}
                    </div>
                  </div>
                )}
              </div>

              {/* Afspeelsnelheid */}
              <button
                onClick={() => {
                  if (isLiveMode) {
                    showToast('Snelheid alleen bij on-demand / afleveringen');
                    return;
                  }
                  const rates = [1, 1.25, 1.5];
                  const next = rates[(rates.indexOf(playbackRate) + 1) % rates.length];
                  setPlaybackRate(next);
                  showToast(`Snelheid: ${next}x`);
                }}
                disabled={isLiveMode}
                title={isLiveMode ? 'Niet beschikbaar bij live TV' : 'Afspeelsnelheid'}
                className={`px-2 py-1.5 rounded-xl border text-[10px] font-bold ${
                  isLiveMode
                    ? 'bg-white/[0.03] border-white/5 text-white/25 cursor-not-allowed'
                    : 'bg-white/[0.06] hover:bg-white/15 border-white/10 text-white/90 cursor-pointer'
                }`}
              >
                {isLiveMode ? 'LIVE' : `${playbackRate}x`}
              </button>

              {/* Bron / IPTV Stream Schakelaar */}
              <div className="relative">
                <button
                  onClick={() => {
                    setIsSourcePopoverOpen((o) => !o);
                    setIsCcPopoverOpen(false);
                    setIsSleepPopoverOpen(false);
                  }}
                  title="Schakel IPTV-bron (Ziggo, NLZiet, Canal+, NPO)"
                  className={`flex items-center gap-1.5 px-2.5 py-1.5 rounded-xl border text-[10px] font-bold transition cursor-pointer ${
                    isSourcePopoverOpen
                      ? 'bg-white/20 border-white/30 text-white'
                      : 'bg-white/[0.06] hover:bg-white/15 border-white/10 text-white/90'
                  }`}
                >
                  <Signal className="w-3.5 h-3.5" style={{ color: theme.accent }} />
                  <span className="hidden md:inline">{activeSource.label}</span>
                </button>

                {isSourcePopoverOpen && (
                  <div className="absolute bottom-12 right-0 w-60 p-3 rounded-2xl bg-black/95 border border-white/15 shadow-2xl space-y-1.5 z-50">
                    <p className="text-[10px] font-bold uppercase tracking-wider text-white/50 mb-1">
                      Stream-bron kiezen
                    </p>
                    {DEFAULT_SOURCES.map((src) => {
                      const active = src.id === selectedSourceId;
                      return (
                        <button
                          key={src.id}
                          onClick={() => switchSource(src)}
                          className={`w-full flex items-center justify-between gap-2 px-2.5 py-2 rounded-xl text-left transition cursor-pointer ${
                            active ? 'bg-white/15 text-white' : 'text-white/75 hover:bg-white/10'
                          }`}
                        >
                          <div className="min-w-0">
                            <p className="text-xs font-bold flex items-center gap-1.5">
                              {src.label}
                              <span className="text-[9px] font-semibold px-1.5 py-0.5 rounded bg-white/10 text-white/70">
                                {src.quality}
                              </span>
                            </p>
                            <p className="text-[10px] text-white/45">
                              {src.bitrate} • {src.ping} • {src.status}
                            </p>
                          </div>
                          {active && <Check className="w-3.5 h-3.5 shrink-0" style={{ color: theme.accent }} />}
                        </button>
                      );
                    })}
                  </div>
                )}
              </div>

              {/* Audio spoor */}
              <button
                onClick={() => {
                  const tracks = ['Dolby Atmos • NL', 'Stereo • NL', 'Origineel • EN'];
                  const next = tracks[(tracks.indexOf(audioTrack) + 1) % tracks.length];
                  setAudioTrack(next);
                  showToast(`Audio: ${next}`);
                }}
                title="Audio-spoor"
                className="hidden md:flex p-2 rounded-xl hover:bg-white/10 text-white/75 hover:text-white cursor-pointer"
              >
                <Headphones className="w-4 h-4" />
              </button>

              {/* Kwaliteit */}
              <button
                onClick={() => {
                  const qs = ['4K HDR', '1080p', '720p'];
                  const next = qs[(qs.indexOf(qualityMode) + 1) % qs.length];
                  setQualityMode(next);
                  showToast(`Kwaliteit: ${next}`);
                }}
                title="Beeldkwaliteit"
                className="px-2.5 py-1.5 rounded-xl bg-white/[0.06] hover:bg-white/15 border border-white/10 text-[10px] font-bold tracking-wider text-white/90 cursor-pointer"
              >
                {qualityMode}
              </button>

              {/* Slaaptimer Popover */}
              <div className="relative">
                <button
                  onClick={() => {
                    setIsSleepPopoverOpen((o) => !o);
                    setIsCcPopoverOpen(false);
                  }}
                  title="Bedtijd / Slaaptimer"
                  className={`p-2 rounded-xl transition cursor-pointer ${
                    sleepMinutesLeft ? 'bg-white/15 text-white' : 'hover:bg-white/10 text-white/70 hover:text-white'
                  }`}
                >
                  <Moon className="w-4 h-4" />
                </button>

                {isSleepPopoverOpen && (
                  <div className="absolute bottom-12 right-0 w-52 p-3 rounded-2xl bg-black/95 border border-white/15 shadow-2xl space-y-1.5 z-50">
                    <p className="text-[10px] font-bold uppercase tracking-wider text-white/50 mb-1">
                      Slaaptimer
                    </p>
                    {[
                      { label: 'Uit', value: null },
                      { label: '15 minuten', value: 15 },
                      { label: '30 minuten', value: 30 },
                      { label: '60 minuten', value: 60 },
                      { label: 'Einde programma', value: 'end' },
                    ].map((opt) => (
                      <button
                        key={opt.label}
                        onClick={() => {
                          setSleepMinutesLeft(opt.value);
                          setIsSleepPopoverOpen(false);
                          showToast(opt.value ? `Slaaptimer: ${opt.label}` : 'Slaaptimer uit');
                        }}
                        className={`w-full text-left px-2.5 py-1.5 rounded-lg text-xs cursor-pointer flex items-center justify-between ${
                          sleepMinutesLeft === opt.value ? 'bg-white/15 text-white' : 'text-white/70 hover:bg-white/5'
                        }`}
                      >
                        {opt.label}
                        {sleepMinutesLeft === opt.value && <Check className="w-3.5 h-3.5" />}
                      </button>
                    ))}
                    <button
                      onClick={() => {
                        setIsSleepPopoverOpen(false);
                        setIsSleeping(true);
                        setIsPlaying(false);
                      }}
                      className="w-full mt-1 px-2.5 py-1.5 rounded-lg text-[11px] font-semibold text-white cursor-pointer"
                      style={{ backgroundColor: `${theme.accent}35`, color: theme.accent }}
                    >
                      Simuleer aflopen
                    </button>
                  </div>
                )}
              </div>

              {/* PiP vervangen door Info-knop */}
              <button
                onClick={() => setInfoChannel(activeChannel)}
                title="Info over programma / serie (I)"
                className="p-2 rounded-xl hover:bg-white/10 text-white/75 hover:text-white transition cursor-pointer"
              >
                <Info className="w-4 h-4" />
              </button>

              {/* EPG Gids */}
              <button
                onClick={() => {
                  setIsEpgOpen(true);
                  setIsSettingsOpen(false);
                }}
                title="TV Gids (G)"
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-white/10 hover:bg-white/20 border border-white/10 text-xs font-medium text-white cursor-pointer"
              >
                <Calendar className="w-3.5 h-3.5" />
                <span className="hidden sm:inline">Gids</span>
              </button>

              {/* Fullscreen */}
              <button
                onClick={toggleFullscreenMode}
                title="Volledig scherm (F)"
                className="p-2 rounded-xl hover:bg-white/10 text-white/75 hover:text-white cursor-pointer"
              >
                {isFocusFullscreen ? <Minimize className="w-4 h-4" /> : <Maximize className="w-4 h-4" />}
              </button>
            </div>
          </div>
        </footer>
      </main>

      {/* --- 5. INSTELLINGEN SLIDE-OVER (S) --- */}
      <div className={`fixed inset-0 z-50 transition-all duration-300 ${isSettingsOpen ? 'pointer-events-auto' : 'pointer-events-none'}`}>
        <div
          onClick={() => setIsSettingsOpen(false)}
          className={`absolute inset-0 bg-black/70 backdrop-blur-sm transition-opacity ${isSettingsOpen ? 'opacity-100' : 'opacity-0'}`}
        />
        <aside
          className={`absolute top-0 right-0 bottom-0 w-full max-w-md border-l border-white/10 shadow-2xl flex flex-col transition-transform duration-300 backdrop-blur-2xl ${
            isSettingsOpen ? 'translate-x-0' : 'translate-x-full'
          }`}
          style={{ backgroundColor: theme.surface }}
        >
          <div className="flex items-center justify-between px-6 py-5 border-b border-white/10">
            <div>
              <h2 className="text-base font-bold text-white flex items-center gap-2">
                <Settings className="w-4 h-4" style={{ color: theme.accent }} />
                Instellingen
              </h2>
              <p className="text-xs text-white/45">Personaliseer jouw VibeTV ervaring</p>
            </div>
            <button
              onClick={() => setIsSettingsOpen(false)}
              className="p-2 rounded-full bg-white/5 hover:bg-white/15 text-white/70 cursor-pointer"
            >
              <X className="w-4 h-4" />
            </button>
          </div>

          <div className="flex-1 overflow-y-auto px-6 py-5 space-y-6">
            {/* Themes */}
            <section>
              <h3 className="text-[11px] font-bold uppercase tracking-wider text-white/50 mb-3 flex items-center gap-1.5">
                <Palette className="w-3.5 h-3.5" /> Kleurthema
              </h3>
              <div className="grid grid-cols-2 gap-2.5">
                {Object.values(THEMES).map((t) => {
                  const active = t.id === themeId;
                  return (
                    <button
                      key={t.id}
                      onClick={() => {
                        setThemeId(t.id);
                        showToast(`Thema: ${t.name}`);
                      }}
                      className={`p-3 rounded-2xl border text-left transition cursor-pointer ${
                        active ? 'bg-white/10' : 'bg-white/[0.03] border-white/10 hover:bg-white/[0.06]'
                      }`}
                      style={active ? { borderColor: t.accent, boxShadow: `0 0 20px ${t.glow}` } : undefined}
                    >
                      <div className="flex items-center gap-1.5 mb-2">
                        {t.swatches.map((hex) => (
                          <span key={hex} className="w-3.5 h-3.5 rounded-full border border-white/20" style={{ backgroundColor: hex }} />
                        ))}
                      </div>
                      <p className="text-xs font-bold text-white">{t.name}</p>
                    </button>
                  );
                })}
              </div>
            </section>

            {/* Weergave & Afspelen (minimalistisch voor Android TV) */}
            <section className="space-y-3.5">
              <h3 className="text-[11px] font-bold uppercase tracking-wider text-white/50">Weergave & Afspelen</h3>

              <div className="space-y-1.5">
                <div className="flex justify-between text-xs">
                  <span className="text-white/85">Ambient Glow</span>
                  <span className="text-white/50">{settings.glowIntensity}%</span>
                </div>
                <input
                  type="range"
                  min="0"
                  max="100"
                  value={settings.glowIntensity}
                  onChange={(e) => updateSetting('glowIntensity', Number(e.target.value))}
                  className="w-full h-1.5 accent-white cursor-pointer"
                />
              </div>

              <div className="flex items-center justify-between">
                <span className="text-xs text-white/85">Auto-play in carrousel</span>
                <button
                  type="button"
                  role="switch"
                  aria-checked={settings.autoPlayCarousel}
                  onClick={() => updateSetting('autoPlayCarousel', !settings.autoPlayCarousel)}
                  className={`relative w-11 h-6 rounded-full transition-colors duration-300 cursor-pointer border ${
                    settings.autoPlayCarousel ? 'border-transparent' : 'bg-white/10 border-white/15'
                  }`}
                  style={settings.autoPlayCarousel ? { backgroundColor: theme.accent } : undefined}
                >
                  <span
                    className={`block w-4 h-4 rounded-full bg-white shadow-md transform transition-transform duration-300 ${
                      settings.autoPlayCarousel ? 'translate-x-6' : 'translate-x-1'
                    }`}
                  />
                </button>
              </div>
            </section>

            {/* Taal & Ondertitels */}
            <section className="space-y-3">
              <h3 className="text-[11px] font-bold uppercase tracking-wider text-white/50">Taal & Ondertitels</h3>
              <div className="flex items-center justify-between">
                <span className="text-xs text-white/85">Ondertitels</span>
                <select
                  value={settings.subtitleLang}
                  onChange={(e) => updateSetting('subtitleLang', e.target.value)}
                  className="bg-black/60 border border-white/15 rounded-lg px-2.5 py-1 text-xs text-white"
                >
                  {['Uit', 'Nederlands', 'Engels'].map((l) => (
                    <option key={l} value={l}>{l}</option>
                  ))}
                </select>
              </div>
              <div className="flex items-center justify-between">
                <span className="text-xs text-white/85">Slaaptimer</span>
                <select
                  value={sleepMinutesLeft ?? ''}
                  onChange={(e) => {
                    const v = e.target.value;
                    setSleepMinutesLeft(v === '' ? null : v === 'end' ? 'end' : Number(v));
                  }}
                  className="bg-black/60 border border-white/15 rounded-lg px-2.5 py-1 text-xs text-white"
                >
                  <option value="">Uit</option>
                  <option value="15">15 min</option>
                  <option value="30">30 min</option>
                  <option value="60">60 min</option>
                  <option value="end">Einde prog.</option>
                </select>
              </div>
            </section>
          </div>
        </aside>
      </div>

      {/* --- 6. INTERACTIEVE EPG / PROGRAMMAGIDS DRAWER --- */}
      <div className={`fixed inset-0 z-50 transition-all duration-300 ${isEpgOpen ? 'pointer-events-auto' : 'pointer-events-none'}`}>
        <div
          onClick={() => setIsEpgOpen(false)}
          className={`absolute inset-0 bg-black/70 backdrop-blur-sm transition-opacity duration-300 ${isEpgOpen ? 'opacity-100' : 'opacity-0'}`}
        />
        <aside
          className={`absolute top-0 right-0 bottom-0 w-full max-w-md border-l border-white/10 shadow-2xl flex flex-col transition-transform duration-300 backdrop-blur-2xl ${
            isEpgOpen ? 'translate-x-0' : 'translate-x-full'
          }`}
          style={{ backgroundColor: theme.surface }}
        >
          <div className="flex items-center justify-between px-6 py-5 border-b border-white/10">
            <div>
              <h2 className="text-base font-bold text-white flex items-center gap-2">
                <Calendar className="w-4 h-4" style={{ color: theme.accent }} />
                TV Gids (EPG)
              </h2>
              <p className="text-xs text-white/45">Markeer programma's om direct over te schakelen</p>
            </div>
            <button
              onClick={() => setIsEpgOpen(false)}
              className="p-2 rounded-full bg-white/5 hover:bg-white/15 text-white/70 cursor-pointer"
            >
              <X className="w-4 h-4" />
            </button>
          </div>

          <div className="flex-1 overflow-y-auto px-4 py-4 space-y-2.5">
            {reminders.length > 0 && (
              <div className="mb-3 p-3 rounded-2xl bg-white/[0.04] border border-white/10">
                <div className="flex items-center justify-between mb-2">
                  <span className="text-[11px] font-bold uppercase tracking-wider" style={{ color: theme.accent }}>
                    Gemarkeerd ({reminders.length})
                  </span>
                  <button
                    onClick={() => {
                      setIsEpgOpen(false);
                      triggerDemoReminder();
                    }}
                    className="text-[10px] font-semibold text-white/70 hover:text-white underline cursor-pointer"
                  >
                    Test melding
                  </button>
                </div>
                {reminders.map((r) => (
                  <div key={r.id} className="flex items-center justify-between text-xs py-1">
                    <span className="text-white/85 truncate">{r.title} <span className="text-white/45">({r.start})</span></span>
                    <button
                      onClick={() => {
                        goToChannelById(r.channelId);
                        setIsEpgOpen(false);
                      }}
                      className="text-[10px] font-bold cursor-pointer shrink-0 ml-2"
                      style={{ color: theme.accent }}
                    >
                      Kijk nu
                    </button>
                  </div>
                ))}
              </div>
            )}

            {channels.map((ch) => {
              const isSelected = ch.id === activeChannel.id;
              const isNextMarked = reminders.some((r) => r.id === `${ch.id}-${ch.nextProgram.title}`);
              return (
                <div
                  key={ch.id}
                  onClick={() => {
                    goToChannelById(ch.id);
                    setIsEpgOpen(false);
                  }}
                  className={`flex gap-3 p-2.5 rounded-2xl border transition cursor-pointer ${
                    isSelected ? 'bg-white/10 border-white/30' : 'bg-white/[0.03] hover:bg-white/[0.07] border-white/5'
                  }`}
                >
                  <div className="relative w-24 aspect-video rounded-xl overflow-hidden shrink-0 border border-white/10">
                    <ProgramStillImage
                      src={ch.stillUrl}
                      alt={ch.name}
                      fallbackGradient={ch.fallbackGradient}
                      isPlaying={false}
                      isActive={false}
                    />
                    {isSelected && (
                      <span className="absolute top-1 left-1 px-1.5 py-0.5 rounded bg-red-600 text-[8px] font-bold uppercase text-white">
                        Live
                      </span>
                    )}
                  </div>

                  <div className="flex-1 min-w-0 flex flex-col justify-between">
                    <div>
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-[10px] font-bold uppercase tracking-wider truncate" style={{ color: theme.accent }}>
                          {ch.name}
                        </span>
                        <span className="text-[10px] text-white/45 shrink-0">{ch.currentProgram.start}</span>
                      </div>
                      <p className="text-xs font-bold text-white truncate">{ch.currentProgram.title}</p>
                      <div className="flex items-center justify-between gap-2 mt-0.5">
                        <p className="text-[10px] text-white/50 truncate">
                          Straks ({ch.nextProgram.start}): {ch.nextProgram.title}
                        </p>
                        <div className="flex items-center gap-1 shrink-0">
                          <button
                            onClick={(e) => {
                              e.stopPropagation();
                              setInfoChannel(ch);
                              setIsEpgOpen(false);
                            }}
                            title="Meer informatie"
                            className="p-1 rounded-lg bg-white/5 hover:bg-white/15 text-white/70 hover:text-white cursor-pointer"
                          >
                            <Info className="w-3 h-3" />
                          </button>
                          <button
                            onClick={(e) => {
                              e.stopPropagation();
                              goToChannelById(ch.id);
                              startCinemaMode(null, e);
                            }}
                            title="Kijk nu volledig scherm"
                            className="p-1 rounded-lg text-white cursor-pointer hover:opacity-90"
                            style={{ backgroundColor: theme.accent }}
                          >
                            <Play className="w-3 h-3 fill-current" />
                          </button>
                          <button
                            onClick={(e) => toggleReminder(ch, ch.nextProgram, e)}
                            title={isNextMarked ? 'Verwijder herinnering' : 'Markeer programma'}
                            className={`p-1 rounded-lg cursor-pointer transition ${
                              isNextMarked ? 'text-white' : 'bg-white/5 hover:bg-white/15 text-white/60 hover:text-white'
                            }`}
                            style={isNextMarked ? { backgroundColor: theme.accent } : undefined}
                          >
                            {isNextMarked ? <BellRing className="w-3 h-3" /> : <Bell className="w-3 h-3" />}
                          </button>
                        </div>
                      </div>
                    </div>

                    <div className="w-full h-1 rounded-full bg-white/10 overflow-hidden mt-1.5">
                      <div
                        className="h-full rounded-full"
                        style={{
                          width: `${ch.currentProgram.progress}%`,
                          backgroundColor: theme.accent,
                        }}
                      />
                    </div>
                  </div>
                </div>
              );
            })}
          </div>
        </aside>
      </div>

      {/* --- 7. ZERO-UI VOLLEDIG SCHERM KIJKMODUS --- */}
      {isFocusFullscreen && (
        <div
          onClick={handleCinemaSurfaceClick}
          className="fixed inset-0 z-[60] bg-black overflow-hidden cursor-pointer select-none"
        >
          {/* Volledig scherm bewegende still / video-simulatie */}
          <div className="absolute inset-0">
            <ProgramStillImage
              key={(activeEpisode?.id || activeChannel.id) + '-cinema'}
              src={activeEpisode?.stillUrl || activeChannel.stillUrl}
              alt={activeEpisode?.title || activeChannel.currentProgram.title}
              fallbackGradient={activeChannel.fallbackGradient}
              isPlaying={isPlaying && !isSleeping}
              isActive={true}
            />
          </div>

          {/* Korte hint bij openen */}
          <div
            className={`fixed top-8 left-1/2 -translate-x-1/2 z-40 transition-opacity duration-500 pointer-events-none ${
              cinemaHintVisible && !cinemaControlsVisible ? 'opacity-100' : 'opacity-0'
            }`}
          >
            <div className="px-4 py-1.5 rounded-full bg-black/65 backdrop-blur-md border border-white/15 text-xs font-medium text-white/90 shadow-xl">
              Klik ergens voor bediening
            </div>
          </div>

          {/* Live ondertiteling */}
          {ccEnabled && (
            <div
              className={`fixed left-0 right-0 z-20 flex justify-center px-6 pointer-events-none transition-all duration-300 ${
                cinemaControlsVisible ? 'bottom-36' : 'bottom-12'
              }`}
            >
              <span
                className={`px-4 py-1.5 rounded-xl border border-white/10 font-medium text-white shadow-2xl ${subtitleSizeClass} ${
                  settings.subtitleBg === 'Donker' ? 'bg-black/80' : 'bg-black/30 backdrop-blur-sm'
                }`}
              >
                {subtitleText}
              </span>
            </div>
          )}

          {/* BOVENBALK (alleen zichtbaar na klik) */}
          <div
            onClick={(e) => {
              e.stopPropagation();
              resetCinemaHideTimer();
            }}
            className={`fixed top-0 left-0 right-0 z-30 px-4 sm:px-8 pt-6 pb-12 bg-gradient-to-b from-black/90 via-black/50 to-transparent flex items-center justify-between gap-4 transition-all duration-300 ${
              cinemaControlsVisible
                ? 'opacity-100 translate-y-0 pointer-events-auto'
                : 'opacity-0 -translate-y-4 pointer-events-none'
            }`}
          >
            <div className="flex items-center gap-3 min-w-0">
              <button
                onClick={toggleFullscreenMode}
                title="Terug naar overzicht (Esc)"
                className="p-2.5 rounded-full bg-white/10 hover:bg-white/20 border border-white/15 text-white cursor-pointer"
              >
                <ChevronLeft className="w-5 h-5" />
              </button>
              <div className="min-w-0">
                <p className="text-[11px] font-bold uppercase tracking-wider truncate" style={{ color: theme.accent }}>
                  {activeEpisode ? `${activeEpisode.code} • ${activeEpisode.channelName}` : `LIVE • ${activeChannel.name}`}
                </p>
                <h2 className="text-base sm:text-xl font-bold text-white truncate">
                  {activeEpisode ? activeEpisode.title : activeChannel.currentProgram.title}
                </h2>
              </div>
            </div>

            <div className="flex items-center gap-2 shrink-0">
              <button
                onClick={() => setInfoChannel(activeChannel)}
                title="Info over programma (I)"
                className="p-2.5 rounded-full bg-white/10 hover:bg-white/20 border border-white/15 text-white cursor-pointer"
              >
                <Info className="w-4 h-4" />
              </button>
              <button
                onClick={cycleTheme}
                title="Wissel thema"
                className="p-2.5 rounded-full bg-white/10 hover:bg-white/20 border border-white/15 text-white cursor-pointer"
              >
                <Palette className="w-4 h-4" />
              </button>
              <button
                onClick={() => {
                  setIsSettingsOpen(true);
                  setIsEpgOpen(false);
                }}
                title="Instellingen (S)"
                className="p-2.5 rounded-full bg-white/10 hover:bg-white/20 border border-white/15 text-white cursor-pointer"
              >
                <Settings className="w-4 h-4" />
              </button>
            </div>
          </div>

          {/* ONDERBALK MET SCRUBBER & CONTROLS (schuift soepel in beeld bij klik) */}
          <div
            onClick={(e) => {
              e.stopPropagation();
              resetCinemaHideTimer();
            }}
            className={`fixed bottom-0 left-0 right-0 z-30 px-4 sm:px-8 pt-12 pb-6 bg-gradient-to-t from-black/95 via-black/70 to-transparent transition-all duration-300 ${
              cinemaControlsVisible
                ? 'opacity-100 translate-y-0 pointer-events-auto'
                : 'opacity-0 translate-y-4 pointer-events-none'
            }`}
          >
            {/* Interactieve voortgangsbalk / scrubber */}
            <div className="max-w-5xl mx-auto mb-4 flex items-center gap-3">
              <span className="text-[11px] font-mono text-white/75 w-12">
                {formatTimecode(liveSeconds + timeshiftOffset)}
              </span>
              <input
                type="range"
                min="-3600"
                max="0"
                value={timeshiftOffset}
                onChange={(e) => setTimeshiftOffset(Number(e.target.value))}
                className="flex-1 h-1.5 accent-white cursor-pointer"
              />
              <span className="text-[11px] font-mono text-white/60 w-12 text-right">
                {timeshiftOffset < 0 ? `-${formatTimecode(Math.abs(timeshiftOffset))}` : 'LIVE'}
              </span>
            </div>

            {/* Bedieningsknoppen */}
            <div className="max-w-5xl mx-auto flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-2">
                <button
                  onClick={() => seekRelative(-10)}
                  disabled={isLiveMode}
                  className={`p-2.5 rounded-full ${
                    isLiveMode
                      ? 'bg-white/5 text-white/25 cursor-not-allowed'
                      : 'bg-white/10 hover:bg-white/20 text-white cursor-pointer'
                  }`}
                  title={isLiveMode ? 'Niet beschikbaar bij live TV' : '10s terug'}
                >
                  <RotateCcw className="w-4 h-4" />
                </button>
                <button
                  onClick={() => setIsPlaying((p) => !p)}
                  className="w-11 h-11 rounded-full text-white flex items-center justify-center shadow-lg cursor-pointer"
                  style={{ backgroundColor: theme.accent, boxShadow: `0 0 24px ${theme.glow}` }}
                  title="Afspelen / Pauzeren"
                >
                  {isPlaying ? <Pause className="w-5 h-5" /> : <Play className="w-5 h-5 ml-0.5" />}
                </button>
                <button
                  onClick={() => seekRelative(10)}
                  disabled={isLiveMode}
                  className={`p-2.5 rounded-full ${
                    isLiveMode
                      ? 'bg-white/5 text-white/25 cursor-not-allowed'
                      : 'bg-white/10 hover:bg-white/20 text-white cursor-pointer'
                  }`}
                  title={isLiveMode ? 'Niet beschikbaar bij live TV' : '10s vooruit'}
                >
                  <RotateCw className="w-4 h-4" />
                </button>
                <button
                  onClick={() => setIsMuted((m) => !m)}
                  className="p-2.5 rounded-full bg-white/10 hover:bg-white/20 text-white cursor-pointer ml-1"
                  title="Dempen (M)"
                >
                  {isMuted || volume === 0 ? <VolumeX className="w-4 h-4 text-red-400" /> : <Volume2 className="w-4 h-4" />}
                </button>
              </div>

              <div className="flex items-center gap-2">
                <button
                  onClick={() => {
                    const nextIdx = (DEFAULT_SOURCES.findIndex((s) => s.id === selectedSourceId) + 1) % DEFAULT_SOURCES.length;
                    switchSource(DEFAULT_SOURCES[nextIdx]);
                  }}
                  className="flex items-center gap-1.5 px-3 py-2 rounded-full bg-white/10 hover:bg-white/20 border border-white/15 text-xs font-semibold text-white cursor-pointer"
                  title="Wissel naar volgende IPTV-bron"
                >
                  <Signal className="w-3.5 h-3.5" style={{ color: theme.accent }} />
                  {activeSource.label}
                </button>
                <button
                  onClick={toggleCcQuick}
                  className={`p-2.5 rounded-full border cursor-pointer ${
                    ccEnabled ? 'bg-white/20 border-white/40 text-white' : 'bg-white/10 border-transparent text-white/75'
                  }`}
                  title="Ondertiteling (C)"
                >
                  <Subtitles className="w-4 h-4" />
                </button>
                <button
                  onClick={playNextEpisode}
                  className="flex items-center gap-1.5 px-4 py-2 rounded-full bg-white/10 hover:bg-white/20 border border-white/15 text-xs font-semibold text-white cursor-pointer"
                >
                  Volgende <ArrowRight className="w-3.5 h-3.5" />
                </button>
                <button
                  onClick={toggleFullscreenMode}
                  className="p-2.5 rounded-full bg-white/10 hover:bg-white/20 border border-white/15 text-white cursor-pointer"
                  title="Sluit volledig scherm (Esc)"
                >
                  <Minimize className="w-4 h-4" />
                </button>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* --- PROGRAMMA / SERIE / FILM INFO MODAL --- */}
      {infoChannel && (
        <div
          onClick={() => setInfoChannel(null)}
          className="fixed inset-0 z-[70] bg-black/80 backdrop-blur-md flex items-center justify-center p-4"
        >
          <div
            onClick={(e) => e.stopPropagation()}
            className="w-full max-w-3xl max-h-[90vh] overflow-y-auto no-scrollbar rounded-3xl border border-white/15 shadow-2xl"
            style={{ backgroundColor: theme.surface }}
          >
            {/* Header afbeelding */}
            <div className="relative h-48 sm:h-60 w-full overflow-hidden">
              <ProgramStillImage
                src={infoChannel.stillUrl}
                alt={infoChannel.currentProgram.title}
                fallbackGradient={infoChannel.fallbackGradient}
                isPlaying={false}
                isActive={true}
              />
              <div className="absolute inset-0 bg-gradient-to-t from-black via-black/45 to-black/20" />
              <button
                onClick={() => setInfoChannel(null)}
                className="absolute top-4 right-4 p-2 rounded-full bg-black/60 hover:bg-black text-white cursor-pointer border border-white/15"
              >
                <X className="w-4 h-4" />
              </button>
              <div className="absolute bottom-4 left-6 right-6">
                <div className="flex flex-wrap items-center gap-2 mb-1.5">
                  <span
                    className="px-2.5 py-0.5 rounded-full text-[10px] font-bold uppercase tracking-wider text-white"
                    style={{ backgroundColor: theme.accent }}
                  >
                    {infoChannel.category}
                  </span>
                  <span className="px-2 py-0.5 rounded-full bg-white/15 text-[10px] font-semibold text-white">
                    {infoChannel.quality}
                  </span>
                  <span className="px-2 py-0.5 rounded-full bg-white/15 text-[10px] font-semibold text-white">
                    2 Seizoenen • 6 Afleveringen
                  </span>
                  <span className="text-[11px] text-white/75 ml-1">
                    {infoChannel.currentProgram.start} – {infoChannel.currentProgram.end}
                  </span>
                </div>
                <h2 className="text-2xl sm:text-3xl font-extrabold text-white">
                  {infoChannel.currentProgram.title}
                </h2>
              </div>
            </div>

            {/* Details, Beoordeling, Seizoenen & Voorstellen */}
            <div className="p-6 space-y-6">
              <div>
                <p className="text-xs font-bold uppercase tracking-wider text-white/50 mb-1">
                  Over dit programma • {infoChannel.name}
                </p>
                <p className="text-sm text-white/85 leading-relaxed">
                  {infoChannel.currentProgram.subtitle}
                </p>
              </div>

              {/* Acties & Beoordelen */}
              <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
                <div className="flex flex-wrap items-center gap-2">
                  <button
                    onClick={() => {
                      goToChannelById(infoChannel.id);
                      setInfoChannel(null);
                      startCinemaMode(null);
                    }}
                    className="flex items-center gap-2 px-5 py-2.5 rounded-full text-xs sm:text-sm font-bold text-white cursor-pointer hover:opacity-90"
                    style={{ backgroundColor: theme.accent, boxShadow: `0 8px 25px ${theme.glow}` }}
                  >
                    <Play className="w-4 h-4 fill-current" />
                    Kijk nu
                  </button>
                  <button
                    onClick={(e) => toggleFavorite(infoChannel.id, e)}
                    className="flex items-center gap-1.5 px-3.5 py-2.5 rounded-full bg-white/10 hover:bg-white/20 text-xs font-semibold text-white cursor-pointer"
                  >
                    <Heart
                      className={`w-4 h-4 ${
                        favorites.includes(infoChannel.id) ? 'fill-pink-500 text-pink-500' : 'text-white/80'
                      }`}
                    />
                    {favorites.includes(infoChannel.id) ? 'Favoriet' : 'Bewaar'}
                  </button>
                  <button
                    onClick={(e) => toggleReminder(infoChannel, infoChannel.nextProgram, e)}
                    className="flex items-center gap-1.5 px-3.5 py-2.5 rounded-full bg-white/10 hover:bg-white/20 text-xs font-semibold text-white cursor-pointer"
                  >
                    <Bell className="w-4 h-4" />
                    Markeer
                  </button>
                </div>

                {/* 5-sterren + Like/Dislike */}
                <div className="flex items-center gap-2 px-3 py-1.5 rounded-full bg-white/[0.05] border border-white/10">
                  <div className="flex items-center gap-0.5">
                    {[1, 2, 3, 4, 5].map((star) => {
                      const currentStars = ratings[infoChannel.id]?.stars || 0;
                      return (
                        <button
                          key={star}
                          onClick={() => setChannelRating(infoChannel.id, { stars: star })}
                          className="p-0.5 cursor-pointer"
                          title={`Geef ${star} sterren`}
                        >
                          <Star
                            className={`w-4 h-4 transition ${
                              star <= currentStars
                                ? 'fill-amber-400 text-amber-400'
                                : 'text-white/30 hover:text-white/70'
                            }`}
                          />
                        </button>
                      );
                    })}
                  </div>
                  <span className="w-px h-4 bg-white/15" />
                  <button
                    onClick={() =>
                      setChannelRating(infoChannel.id, {
                        vote: ratings[infoChannel.id]?.vote === 'up' ? null : 'up',
                      })
                    }
                    className={`p-1 rounded-full cursor-pointer ${
                      ratings[infoChannel.id]?.vote === 'up' ? 'text-emerald-400' : 'text-white/50 hover:text-white'
                    }`}
                    title="Leuk"
                  >
                    <ThumbsUp className="w-3.5 h-3.5" />
                  </button>
                  <button
                    onClick={() =>
                      setChannelRating(infoChannel.id, {
                        vote: ratings[infoChannel.id]?.vote === 'down' ? null : 'down',
                      })
                    }
                    className={`p-1 rounded-full cursor-pointer ${
                      ratings[infoChannel.id]?.vote === 'down' ? 'text-red-400' : 'text-white/50 hover:text-white'
                    }`}
                    title="Minder leuk"
                  >
                    <ThumbsDown className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>

              {/* Seizoenen & Afleveringen met Gekeken-status */}
              <div className="space-y-3">
                <div className="flex items-center justify-between">
                  <p className="text-xs font-bold uppercase tracking-wider text-white/60">
                    Afleveringen
                  </p>
                  <div className="flex items-center gap-1.5">
                    {[1, 2].map((s) => (
                      <button
                        key={s}
                        onClick={() => setSelectedSeason(s)}
                        className={`px-3 py-1 rounded-full text-[11px] font-semibold cursor-pointer transition ${
                          selectedSeason === s ? 'text-white' : 'bg-white/5 text-white/60 hover:bg-white/10'
                        }`}
                        style={selectedSeason === s ? { backgroundColor: theme.accent } : undefined}
                      >
                        Seizoen {s}
                      </button>
                    ))}
                  </div>
                </div>

                <div className="space-y-2">
                  {[1, 2, 3].map((epNum) => {
                    const code = `S0${selectedSeason}E0${epNum}`;
                    const epId = `${infoChannel.id}-${code.toLowerCase()}`;
                    const isWatched = watchedEpisodes.includes(epId);
                    const epTitle =
                      epNum === 1
                        ? infoChannel.currentProgram.title
                        : epNum === 2
                        ? infoChannel.nextProgram.title
                        : infoChannel.laterProgram.title;
                    return (
                      <div
                        key={epId}
                        className="flex items-center justify-between gap-3 p-3 rounded-2xl bg-white/[0.04] border border-white/10 hover:bg-white/[0.07] transition"
                      >
                        <div className="min-w-0 flex-1">
                          <div className="flex items-center gap-2">
                            <span className="text-[10px] font-bold" style={{ color: theme.accent }}>
                              {code}
                            </span>
                            <p className="text-xs font-bold text-white truncate">{epTitle}</p>
                            {isWatched && (
                              <span className="px-1.5 py-0.5 rounded bg-emerald-500/20 text-emerald-300 text-[9px] font-bold uppercase">
                                Gekeken
                              </span>
                            )}
                          </div>
                          <div className="w-full max-w-[180px] h-1 rounded-full bg-white/10 mt-1.5 overflow-hidden">
                            <div
                              className="h-full rounded-full"
                              style={{
                                width: isWatched ? '100%' : epNum === 1 ? '65%' : '0%',
                                backgroundColor: isWatched ? '#10b981' : theme.accent,
                              }}
                            />
                          </div>
                        </div>

                        <div className="flex items-center gap-1.5 shrink-0">
                          <button
                            onClick={(e) => toggleWatchedEpisode(epId, e)}
                            title={isWatched ? 'Markeer als niet gekeken' : 'Markeer als gekeken'}
                            className={`p-2 rounded-xl border cursor-pointer transition ${
                              isWatched
                                ? 'bg-emerald-500/20 border-emerald-500/40 text-emerald-300'
                                : 'bg-white/5 border-white/10 text-white/60 hover:text-white'
                            }`}
                          >
                            {isWatched ? <Eye className="w-3.5 h-3.5" /> : <EyeOff className="w-3.5 h-3.5" />}
                          </button>
                          <button
                            onClick={() => {
                              goToChannelById(infoChannel.id);
                              setInfoChannel(null);
                              startCinemaMode({
                                id: epId,
                                code,
                                title: epTitle,
                                duration: '48 min',
                                desc: infoChannel.currentProgram.subtitle,
                                stillUrl: infoChannel.stillUrl,
                                channelId: infoChannel.id,
                                channelName: infoChannel.name,
                              });
                            }}
                            className="p-2 rounded-xl text-white cursor-pointer"
                            style={{ backgroundColor: theme.accent }}
                            title="Speel aflevering"
                          >
                            <Play className="w-3.5 h-3.5 fill-current" />
                          </button>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>

              {/* Slimme voorstellen: Omdat je dit kijkt */}
              <div className="space-y-2.5 pt-2 border-t border-white/10">
                <p className="text-xs font-bold uppercase tracking-wider text-white/60 flex items-center gap-1.5">
                  <Sparkles className="w-3.5 h-3.5" style={{ color: theme.accent }} />
                  Omdat je dit kijkt
                </p>
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5">
                  {channels
                    .filter((c) => c.id !== infoChannel.id)
                    .slice(0, 3)
                    .map((rec) => (
                      <button
                        key={rec.id}
                        onClick={() => {
                          setInfoChannel(rec);
                          goToChannelById(rec.id);
                        }}
                        className="group relative aspect-video rounded-2xl overflow-hidden border border-white/10 hover:border-white/30 text-left cursor-pointer"
                      >
                        <ProgramStillImage
                          src={rec.stillUrl}
                          alt={rec.currentProgram.title}
                          fallbackGradient={rec.fallbackGradient}
                          isPlaying={false}
                          isActive={false}
                        />
                        <div className="absolute inset-0 bg-gradient-to-t from-black/90 via-black/25 to-transparent" />
                        <div className="absolute bottom-2 left-2.5 right-2.5">
                          <p className="text-[9px] font-bold uppercase tracking-wider" style={{ color: theme.accent }}>
                            {rec.name}
                          </p>
                          <p className="text-[11px] font-bold text-white truncate">
                            {rec.currentProgram.title}
                          </p>
                        </div>
                      </button>
                    ))}
                </div>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* --- SLAAPSTAND OVERLAY --- */}
      {isSleeping && (
        <div className="fixed inset-0 z-[100] bg-black/95 backdrop-blur-xl flex flex-col items-center justify-center text-center p-6">
          <Moon className="w-12 h-12 mb-4 opacity-80" style={{ color: theme.accent }} />
          <h2 className="text-2xl font-bold text-white">Slaapstand geactiveerd</h2>
          <p className="text-sm text-white/50 mt-1 max-w-sm">
            De stream is gepauzeerd door de bedtijd-timer. Welterusten!
          </p>
          <button
            onClick={() => {
              setIsSleeping(false);
              setSleepMinutesLeft(null);
              setIsPlaying(true);
            }}
            className="mt-6 px-6 py-2.5 rounded-full text-sm font-semibold text-white cursor-pointer"
            style={{ backgroundColor: theme.accent }}
          >
            Verder kijken
          </button>
        </div>
      )}
    </div>
  );
}