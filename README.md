# JARVIS AI: Stage 5

Stages 1 to 4 plus Termux integration:
- TERMUX screen: checks Termux, Termux:API (optional) and the run permission
- One-tap COPY SETUP puts the setup commands on your clipboard for Termux
- Approved scripts only: status, storage, packages (fixed files in ~/jarvis-scripts)
- Every script run asks for CONFIRM or CANCEL, or a spoken yes or no
- TEST runs the status script to confirm the connection
- Results (output, errors, exit codes) appear in the command log and are spoken in voice mode
- Termux not installed, permission missing, or no reply within 30 seconds each give a clear message

Security rules in this stage:
- JARVIS never sends spoken or typed text to Termux. Only the fixed script names above can run.
- Gemini cannot run Termux commands. Its replies are text only.

Setup: open TERMUX in JARVIS and follow the steps on screen.
