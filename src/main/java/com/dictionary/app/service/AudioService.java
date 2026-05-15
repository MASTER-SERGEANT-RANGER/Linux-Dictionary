package com.dictionary.app.service;

/**
 * Service for handling audio pronunciation using OS-level TTS engines.
 * - Linux:   espeak / festival
 * - macOS:   say (built-in)
 * - Windows: PowerShell SpeechSynthesizer (built-in)
 */
public class AudioService {
    
    private boolean audioEnabled;
    private final String os;
    
    public AudioService() {
        this.os = System.getProperty("os.name").toLowerCase();
        this.audioEnabled = checkTTSAvailable();
    }
    
    /**
     * Detect if a TTS engine is available on this OS
     */
    private boolean checkTTSAvailable() {
        if (isMac() || isWindows()) {
            // Both Mac and Windows have built-in TTS
            return true;
        }
        
        if (isLinux()) {
            // Check if espeak is installed
            return isCommandAvailable("espeak") || isCommandAvailable("festival");
        }
        
        return false;
    }
    
    /**
     * Check if a terminal command exists on Linux
     */
    private boolean isCommandAvailable(String command) {
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"which", command});
            int exitCode = process.waitFor();
            return exitCode == 0;
        } catch (Exception e) {
            return false;
        }
    }
    
    /**
     * Play pronunciation for a word using OS TTS engine
     * @param word         the word to speak
     * @param pronunciation IPA string (shown in UI, not spoken)
     * @return true if audio played successfully
     */
    public boolean playPronunciation(String word, String pronunciation) {
        if (word == null || word.trim().isEmpty()) {
            System.err.println("✗ No word provided to speak");
            return false;
        }
        
        System.out.println("🔊 Speaking: " + word);
        
        try {
            ProcessBuilder pb;
            
            if (isMac()) {
                // macOS built-in TTS
                pb = new ProcessBuilder("say", "-r", "160", word);
                
            } else if (isWindows()) {
                // Windows PowerShell built-in TTS
                String script = String.format(
                    "Add-Type -AssemblyName System.Speech; " +
                    "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; " +
                    "$s.Rate = 0; " +
                    "$s.Speak('%s');", word
                );
                pb = new ProcessBuilder(
                    "powershell", "-Command", script
                );
                
            } else if (isLinux()) {
                // Try espeak first, fallback to festival
                if (isCommandAvailable("espeak")) {
                    pb = new ProcessBuilder("espeak", "-s", "140", "-a", "180", word);
                } else if (isCommandAvailable("festival")) {
                    pb = new ProcessBuilder("festival", "--tts");
                    pb.redirectInput(ProcessBuilder.Redirect.PIPE);
                } else {
                    System.err.println("✗ No TTS engine found on Linux.");
                    System.err.println("  Install with: sudo apt install espeak");
                    return false;
                }
                
            } else {
                System.err.println("✗ Unsupported operating system: " + os);
                return false;
            }
            
            // Redirect error stream to suppress noise
            pb.redirectErrorStream(true);
            
            // Run in a separate thread so UI doesn't freeze
            final ProcessBuilder finalPb = pb;
            final String finalWord = word;
            
            Thread ttsThread = new Thread(() -> {
                try {
                    Process process = finalPb.start();
                    
                    // If festival, write the word to stdin
                    if (isLinux() && isCommandAvailable("festival") 
                            && !isCommandAvailable("espeak")) {
                        process.getOutputStream().write(
                            (finalWord + "\n").getBytes()
                        );
                        process.getOutputStream().close();
                    }
                    
                    // Wait for speech to complete (max 10 seconds)
                    boolean finished = false;
                    long startTime = System.currentTimeMillis();
                    while (!finished) {
                        try {
                            process.waitFor();
                            finished = true;
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            finished = true;
                        }
                        
                        // Timeout after 10 seconds
                        if (System.currentTimeMillis() - startTime > 10000) {
                            process.destroy();
                            finished = true;
                        }
                    }
                    
                    System.out.println("✓ Speech completed for: " + finalWord);
                    
                } catch (Exception e) {
                    System.err.println("✗ Error during speech: " + e.getMessage());
                    e.printStackTrace();
                }
            });
            
            ttsThread.setDaemon(true);
            ttsThread.setName("TTS-Thread");
            ttsThread.start();
            
            return true;
            
        } catch (Exception e) {
            System.err.println("✗ Failed to start TTS engine");
            e.printStackTrace();
            return false;
        }
    }
    
    /**
     * Read a full definition aloud
     * @param word       the word
     * @param definition the definition text to read
     * @return true if successful
     */
    public boolean readDefinition(String word, String definition) {
        if (word == null || definition == null) return false;
        
        // Combine word and first definition for reading
        String textToRead = word + ". " + definition;
        return playPronunciation(textToRead, "");
    }
    
    /**
     * Stop any currently playing audio
     */
    public void stopAudio() {
        // Kill any running TTS processes
        try {
            if (isLinux()) {
                Runtime.getRuntime().exec("pkill espeak");
            } else if (isMac()) {
                Runtime.getRuntime().exec("pkill say");
            }
        } catch (Exception e) {
            System.err.println("✗ Could not stop audio: " + e.getMessage());
        }
    }
    
    /**
     * Check if audio is available for a word
     */
    public boolean isAudioAvailable(String word) {
        return audioEnabled;
    }
    
    /**
     * Get the name of the TTS engine being used
     */
    public String getTTSEngine() {
        if (isMac()) return "macOS Say (built-in)";
        if (isWindows()) return "Windows PowerShell Speech";
        if (isLinux()) {
            if (isCommandAvailable("espeak")) return "eSpeak";
            if (isCommandAvailable("festival")) return "Festival";
        }
        return "None";
    }
    
    /**
     * Get TTS installation instructions for Linux
     */
    public String getInstallInstructions() {
        if (isLinux()) {
            return "Install espeak: sudo apt install espeak\n" +
                   "Or festival:   sudo apt install festival";
        }
        return "TTS is built-in on your OS";
    }
    
    public void setAudioEnabled(boolean enabled) {
        this.audioEnabled = enabled;
    }
    
    public boolean isAudioEnabled() {
        return audioEnabled;
    }
    
    // OS detection helpers
    private boolean isMac()     { return os.contains("mac"); }
    private boolean isWindows() { return os.contains("win"); }
    private boolean isLinux()   { return os.contains("nux") || os.contains("nix"); }
}