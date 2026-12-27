const pool = require('../db/config');

/**
 * GET /api/encoding/sgtin?username=xxx
 * Prefisso azienda GS1 dell'utente (configurations, chiave SGTIN_AZIENDA).
 * La dimensione del prefisso è il numero di cifre del valore.
 */
exports.getSgtinConfig = async (req, res) => {
  try {
    const { username } = req.query;
    if (!username) return res.status(400).json({ error: 'username required' });

    const result = await pool.query(
      `SELECT c.config_value
       FROM configurations c
       JOIN users u ON u.usr_id = c.usr_id
       WHERE u.usr_name = $1 AND c.config_key = 'SGTIN_AZIENDA'`,
      [username]
    );
    const companyPrefix = (result.rows[0]?.config_value || '').trim();
    if (!companyPrefix) {
      return res.status(404).json({ error: 'SGTIN_AZIENDA non configurato per questo utente' });
    }
    res.json({ company_prefix: companyPrefix, company_prefix_length: companyPrefix.length });
  } catch (error) {
    console.error('Error reading SGTIN config:', error);
    res.status(500).json({ error: 'Failed to read SGTIN config', details: error.message });
  }
};
