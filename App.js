import React, { useEffect, useState, useRef } from 'react';
import {
  StyleSheet,
  Text,
  View,
  TouchableOpacity,
  ScrollView,
  NativeModules,
  NativeEventEmitter,
  StatusBar,
  SafeAreaView
} from 'react-native';

const { AfreeBotModule } = NativeModules;
const eventEmitter = AfreeBotModule ? new NativeEventEmitter(AfreeBotModule) : null;

export default function App() {
  const [serviceEnabled, setServiceEnabled] = useState(false);
  const [isRunning, setIsRunning] = useState(false);
  const [stats, setStats] = useState({ clicked: 0, skipped: 0, scrolled: 0, errors: 0 });
  const [glyphs, setGlyphs] = useState({ liked: [], notLiked: [] });
  const [logs, setLogs] = useState([]);
  const scrollRef = useRef(null);

  const addLog = (msg) => {
    const time = new Date().toLocaleTimeString();
    setLogs((prev) => [...prev.slice(-80), `[${time}] ${msg}`]);
  };

  const refreshStatus = async () => {
    if (!AfreeBotModule) {
      addLog('Module natif AfreeBotModule introuvable.');
      return;
    }
    try {
      const enabled = await AfreeBotModule.isAccessibilityServiceEnabled();
      setServiceEnabled(enabled);
      const running = await AfreeBotModule.isBotRunning();
      setIsRunning(running);
      const savedGlyphs = await AfreeBotModule.getKnownGlyphs();
      setGlyphs(savedGlyphs || { liked: [], notLiked: [] });
    } catch (e) {
      addLog(`Erreur statut : ${e.message}`);
    }
  };

  useEffect(() => {
    refreshStatus();
    if (!eventEmitter) return;

    const logSub = eventEmitter.addListener('onAfreeLog', (event) => {
      if (event && event.message) addLog(event.message);
    });

    const statsSub = eventEmitter.addListener('onAfreeStats', (event) => {
      if (event) setStats(event);
    });

    const glyphSub = eventEmitter.addListener('onAfreeGlyphs', (event) => {
      if (event) setGlyphs(event);
    });

    return () => {
      logSub.remove();
      statsSub.remove();
      glyphSub.remove();
    };
  }, []);

  const handleOpenSettings = () => {
    AfreeBotModule?.openAccessibilitySettings();
  };

  const handleStart = async () => {
    try {
      await AfreeBotModule?.startBot();
      setIsRunning(true);
      addLog('Démarrage du bot sur com.arround.afree...');
    } catch (e) {
      addLog(`Erreur démarrage : ${e.message}`);
    }
  };

  const handleStop = async () => {
    try {
      await AfreeBotModule?.stopBot();
      setIsRunning(false);
      addLog('Bot arrêté.');
    } catch (e) {
      addLog(`Erreur arrêt : ${e.message}`);
    }
  };

  const handleCalibrate = async (type) => {
    try {
      const result = await AfreeBotModule?.calibrateCurrentGlyph(type);
      addLog(result || `Calibration ${type} effectuée.`);
      refreshStatus();
    } catch (e) {
      addLog(`Erreur calibration : ${e.message}`);
    }
  };

  const handleResetGlyphs = async () => {
    try {
      await AfreeBotModule?.resetGlyphs();
      setGlyphs({ liked: [], notLiked: [] });
      addLog('Glyphes réinitialisés.');
    } catch (e) {
      addLog(`Erreur reset : ${e.message}`);
    }
  };

  return (
    <SafeAreaView style={styles.container}>
      <StatusBar barStyle="light-content" backgroundColor="#121212" />
      <Text style={styles.title}>Afree Auto Bot</Text>
      <Text style={styles.subtitle}>Cible : com.arround.afree</Text>

      <View style={styles.card}>
        <Text style={styles.cardTitle}>Statut du service</Text>
        <Text style={[styles.badge, serviceEnabled ? styles.green : styles.red]}>
          Accessibilité : {serviceEnabled ? 'ACTIVÉ' : 'DÉSACTIVÉ'}
        </Text>
        <View style={styles.row}>
          <TouchableOpacity style={styles.btnSecondary} onPress={handleOpenSettings}>
            <Text style={styles.btnText}>Activer Accessibilité</Text>
          </TouchableOpacity>
          <TouchableOpacity style={styles.btnSecondary} onPress={refreshStatus}>
            <Text style={styles.btnText}>Rafraîchir</Text>
          </TouchableOpacity>
        </View>
      </View>

      <View style={styles.card}>
        <Text style={styles.cardTitle}>Contrôle</Text>
        <View style={styles.row}>
          <TouchableOpacity
            style={[styles.btnPrimary, isRunning && styles.btnDisabled]}
            onPress={handleStart}
            disabled={isRunning}
          >
            <Text style={styles.btnText}>▶ Démarrer</Text>
          </TouchableOpacity>
          <TouchableOpacity
            style={[styles.btnDanger, !isRunning && styles.btnDisabled]}
            onPress={handleStop}
            disabled={!isRunning}
          >
            <Text style={styles.btnText}>■ Arrêter</Text>
          </TouchableOpacity>
        </View>
      </View>

      <View style={styles.card}>
        <Text style={styles.cardTitle}>Calibration des glyphes</Text>
        <Text style={styles.infoText}>
          Liké : {glyphs.liked?.join(', ') || 'aucun'} | Non liké : {glyphs.notLiked?.join(', ') || 'aucun'}
        </Text>
        <View style={styles.row}>
          <TouchableOpacity style={styles.btnSecondary} onPress={() => handleCalibrate('liked')}>
            <Text style={styles.btnText}>Mémoriser LIKÉ</Text>
          </TouchableOpacity>
          <TouchableOpacity style={styles.btnSecondary} onPress={() => handleCalibrate('not_liked')}>
            <Text style={styles.btnText}>Mémoriser NON LIKÉ</Text>
          </TouchableOpacity>
        </View>
        <TouchableOpacity style={[styles.btnSecondary, { marginTop: 8 }]} onPress={handleResetGlyphs}>
          <Text style={styles.btnText}>Réinitialiser les glyphes</Text>
        </TouchableOpacity>
      </View>

      <View style={styles.card}>
        <Text style={styles.cardTitle}>Statistiques</Text>
        <Text style={styles.statsText}>
          Likes: {stats.clicked}  |  Skippés: {stats.skipped}  |  Scrolls: {stats.scrolled}  |  Erreurs: {stats.errors}
        </Text>
      </View>

      <View style={[styles.card, styles.logCard]}>
        <Text style={styles.cardTitle}>Logs</Text>
        <ScrollView
          ref={scrollRef}
          onContentSizeChange={() => scrollRef.current?.scrollToEnd({ animated: true })}
        >
          {logs.map((line, i) => (
            <Text key={i} style={styles.logLine}>{line}</Text>
          ))}
        </ScrollView>
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#121212', padding: 16 },
  title: { fontSize: 24, fontWeight: 'bold', color: '#FF7A00', textAlign: 'center', marginTop: 8 },
  subtitle: { fontSize: 13, color: '#9E9E9E', textAlign: 'center', marginBottom: 14 },
  card: { backgroundColor: '#1E1E1E', borderRadius: 10, padding: 12, marginBottom: 10 },
  logCard: { flex: 1, minHeight: 140 },
  cardTitle: { color: '#FFFFFF', fontSize: 14, fontWeight: '600', marginBottom: 6 },
  badge: { fontSize: 13, fontWeight: 'bold', marginBottom: 8 },
  green: { color: '#4CAF50' },
  red: { color: '#F44336' },
  row: { flexDirection: 'row', justifyContent: 'space-between', gap: 8 },
  btnPrimary: { flex: 1, backgroundColor: '#FF7A00', padding: 10, borderRadius: 8, alignItems: 'center' },
  btnDanger: { flex: 1, backgroundColor: '#C62828', padding: 10, borderRadius: 8, alignItems: 'center' },
  btnSecondary: { flex: 1, backgroundColor: '#2C2A30', padding: 10, borderRadius: 8, alignItems: 'center' },
  btnDisabled: { opacity: 0.4 },
  btnText: { color: '#FFFFFF', fontWeight: '600', fontSize: 13 },
  infoText: { color: '#CCCCCC', fontSize: 12, marginBottom: 8 },
  statsText: { color: '#FFFFFF', fontSize: 13, fontWeight: '500' },
  logLine: { color: '#BDBDBD', fontSize: 11, fontFamily: 'monospace', marginBottom: 2 }
});
