const express = require('express');
const router = express.Router();
const encodingController = require('../controllers/encodingController');

// GET /api/encoding/sgtin?username=xxx - Prefisso azienda SGTIN dell'utente
router.get('/sgtin', encodingController.getSgtinConfig);

module.exports = router;
