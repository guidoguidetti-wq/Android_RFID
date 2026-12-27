const pool = require('../db/config');

/**
 * POST /api/log
 * Inserisce un record di log nella tabella log.
 * Body: { userId, logText }
 */
exports.createLog = async (req, res) => {
  try {
    const { userId, logText } = req.body;
    if (!logText) return res.status(400).json({ error: 'logText required' });

    const logTimestamp = new Date().toISOString();
    const logUser     = userId || 'unknown';

    // log_id è generato dal database (identity)
    const result = await pool.query(
      `INSERT INTO log (log_timestamp, log_user, log_text) VALUES ($1, $2, $3) RETURNING log_id`,
      [logTimestamp, logUser, logText]
    );

    console.log(`[LOG] user=${logUser} → ${logText}`);
    res.json({ success: true, log_id: result.rows[0].log_id });
  } catch (error) {
    // Non ritorniamo 500: il logging non deve bloccare l'app client
    console.error('Error writing log:', error);
    res.json({ success: false, error: error.message });
  }
};
