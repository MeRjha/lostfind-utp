package ClasesDAO;

import Objetos.EvidenciaReclamo;
import Objetos.SolicitudReclamo;
import Singlenton.ConexionBD;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SolicitudReclamoDAO {
    private static final String CONSULTA_BASE =
        "SELECT sr.idSolicitud, sr.idObjetoEncontrado, o.idObjeto, sr.idUsuario, sr.fechaSolicitud, " +
        "sr.sustentoPropiedad, sr.estado, sr.motivoRechazo, o.nombre AS nombreObjeto, o.categoria, o.imagen, " +
        "o.color, o.marca, o.lugarReferencia, oe.fechaHallazgo, o.estado AS estadoObjeto, " +
        "u.nombre AS nombreEstudiante, u.apellido AS apellidoEstudiante, u.correoInstitucional, " +
        "sUsuario.nombre AS sedeEstudiante, sObjeto.nombre AS sedeObjeto " +
        "FROM solicitud_reclamo sr JOIN objeto_encontrado oe ON sr.idObjetoEncontrado = oe.idObjetoEncontrado " +
        "JOIN objeto o ON oe.idObjeto = o.idObjeto JOIN usuario u ON sr.idUsuario = u.idUsuario " +
        "LEFT JOIN sede sUsuario ON u.idSede = sUsuario.idSede " +
        "LEFT JOIN sede sObjeto ON o.idSede = sObjeto.idSede ";

    private SolicitudReclamo mapearSolicitud(ResultSet rs) throws SQLException {
        SolicitudReclamo s = new SolicitudReclamo();
        s.setIdSolicitud(rs.getInt("idSolicitud"));
        s.setIdObjetoEncontrado(rs.getInt("idObjetoEncontrado"));
        s.setIdObjeto(rs.getInt("idObjeto"));
        s.setIdUsuario(rs.getInt("idUsuario"));
        s.setFechaSolicitud(rs.getDate("fechaSolicitud"));
        s.setSustentoPropiedad(rs.getString("sustentoPropiedad"));
        s.setEstado(rs.getString("estado"));
        s.setMotivoRechazo(rs.getString("motivoRechazo"));
        s.setNombreObjeto(rs.getString("nombreObjeto"));
        s.setCategoria(rs.getString("categoria"));
        s.setImagen(rs.getString("imagen"));
        s.setNombreEstudiante(rs.getString("nombreEstudiante"));
        s.setApellidoEstudiante(rs.getString("apellidoEstudiante"));
        s.setCorreoInstitucional(rs.getString("correoInstitucional"));
        s.setSedeEstudiante(rs.getString("sedeEstudiante"));
        s.setSedeObjeto(rs.getString("sedeObjeto"));
        s.setColor(rs.getString("color"));
        s.setMarca(rs.getString("marca"));
        s.setLugarReferencia(rs.getString("lugarReferencia"));
        s.setFechaHallazgo(rs.getDate("fechaHallazgo"));
        s.setEstadoObjeto(rs.getString("estadoObjeto"));
        return s;
    }

    public List<SolicitudReclamo> listarSolicitudes(String estado, String categoria, Date fecha, String busqueda) {
        List<SolicitudReclamo> lista = new ArrayList<>();
        String sql = CONSULTA_BASE + "WHERE (? IS NULL OR sr.estado = ?) AND (? IS NULL OR o.categoria = ?) " +
            "AND (? IS NULL OR sr.fechaSolicitud = ?) AND (? = '' OR CAST(sr.idSolicitud AS CHAR) LIKE CONCAT('%', ?, '%') " +
            "OR o.nombre LIKE CONCAT('%', ?, '%') OR u.nombre LIKE CONCAT('%', ?, '%') " +
            "OR u.apellido LIKE CONCAT('%', ?, '%')) ORDER BY sr.fechaSolicitud DESC, sr.idSolicitud DESC";
        try (Connection con = ConexionBD.getInstancia().getConexionNueva();
             PreparedStatement ps = con.prepareStatement(sql)) {
            String e = estado == null || estado.trim().isEmpty() ? null : estado;
            String c = categoria == null || categoria.trim().isEmpty() ? null : categoria;
            String b = busqueda == null ? "" : busqueda.trim();
            ps.setString(1, e); ps.setString(2, e);
            ps.setString(3, c); ps.setString(4, c);
            ps.setDate(5, fecha); ps.setDate(6, fecha);
            for (int i = 7; i <= 11; i++) ps.setString(i, b);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) lista.add(mapearSolicitud(rs));
            }
        } catch (SQLException ex) { System.out.println("Error al listar solicitudes: " + ex.getMessage()); }
        return lista;
    }

    public SolicitudReclamo obtenerSolicitudPorId(int idSolicitud) {
        try (Connection con = ConexionBD.getInstancia().getConexionNueva();
             PreparedStatement ps = con.prepareStatement(CONSULTA_BASE + "WHERE sr.idSolicitud = ?")) {
            ps.setInt(1, idSolicitud);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapearSolicitud(rs);
            }
        } catch (SQLException ex) { System.out.println("Error al obtener solicitud: " + ex.getMessage()); }
        return null;
    }

    public boolean actualizarEstado(int idSolicitud, String nuevoEstado, int idPersonalSAE, String motivoRechazo) {
        if (idSolicitud <= 0 || idPersonalSAE <= 0 || nuevoEstado == null ||
            (!"APROBADO".equalsIgnoreCase(nuevoEstado) && !"RECHAZADO".equalsIgnoreCase(nuevoEstado))) return false;
        nuevoEstado = nuevoEstado.toUpperCase(Locale.ROOT);
        if ("RECHAZADO".equals(nuevoEstado)) {
            if (motivoRechazo == null || motivoRechazo.trim().isEmpty() || motivoRechazo.trim().length() > 500) return false;
            motivoRechazo = motivoRechazo.trim();
        } else motivoRechazo = null;

        try (Connection con = ConexionBD.getInstancia().getConexionNueva()) {
            con.setAutoCommit(false);
            try {
                int idUsuario, idObjetoEncontrado;
                try (PreparedStatement ps = con.prepareStatement(
                        "SELECT idUsuario, idObjetoEncontrado, estado FROM solicitud_reclamo WHERE idSolicitud = ? FOR UPDATE")) {
                    ps.setInt(1, idSolicitud);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next() || !"PENDIENTE".equalsIgnoreCase(rs.getString("estado"))) {
                            con.rollback(); return false;
                        }
                        idUsuario = rs.getInt("idUsuario");
                        idObjetoEncontrado = rs.getInt("idObjetoEncontrado");
                    }
                }
                if ("APROBADO".equals(nuevoEstado)) {
                    try (PreparedStatement ps = con.prepareStatement(
                            "SELECT idObjetoEncontrado FROM objeto_encontrado WHERE idObjetoEncontrado = ? FOR UPDATE")) {
                        ps.setInt(1, idObjetoEncontrado);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (!rs.next()) { con.rollback(); return false; }
                        }
                    }
                    try (PreparedStatement ps = con.prepareStatement(
                            "SELECT COUNT(*) FROM solicitud_reclamo WHERE idObjetoEncontrado = ? AND estado = 'APROBADO'")) {
                        ps.setInt(1, idObjetoEncontrado);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next() && rs.getInt(1) > 0) { con.rollback(); return false; }
                        }
                    }
                }
                try (PreparedStatement ps = con.prepareStatement(
                        "UPDATE solicitud_reclamo SET estado = ?, idPersonalSAE = ?, motivoRechazo = ?, " +
                        "fechaResolucion = NOW() WHERE idSolicitud = ? AND estado = 'PENDIENTE'")) {
                    ps.setString(1, nuevoEstado); ps.setInt(2, idPersonalSAE);
                    ps.setString(3, motivoRechazo); ps.setInt(4, idSolicitud);
                    if (ps.executeUpdate() != 1) { con.rollback(); return false; }
                }
                
                    if ("APROBADO".equals(nuevoEstado)) {
                    try (PreparedStatement ps = con.prepareStatement(
                            "UPDATE objeto o INNER JOIN objeto_encontrado oe ON oe.idObjeto = o.idObjeto "
                            + "SET o.estado = 'Reclamado' WHERE oe.idObjetoEncontrado = ?")) {
                        ps.setInt(1, idObjetoEncontrado);
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = con.prepareStatement(
                            "UPDATE reporte_objeto_perdido r "
                            + "INNER JOIN coincidencia c ON c.idObjetoPerdido = r.idObjetoPerdido "
                            + "SET r.estado = '⛔ Cerrado' "
                            + "WHERE c.idObjetoEncontrado = ? AND r.idUsuario = ?")) {
                        ps.setInt(1, idObjetoEncontrado);
                        ps.setInt(2, idUsuario);
                        ps.executeUpdate();
                    }
                    // Otros estudiantes con coincidencia en este objeto: si ya no les queda ninguna
                    // coincidencia con un objeto disponible, su reporte vuelve a "En búsqueda"
                    try (PreparedStatement ps = con.prepareStatement(
                            "UPDATE reporte_objeto_perdido r "
                            + "INNER JOIN coincidencia c ON c.idObjetoPerdido = r.idObjetoPerdido "
                            + "SET r.estado = ? "
                            + "WHERE c.idObjetoEncontrado = ? AND r.estado = ? "
                            + "AND NOT EXISTS (SELECT 1 FROM coincidencia c2 "
                            + "    INNER JOIN objeto_encontrado oe2 ON oe2.idObjetoEncontrado = c2.idObjetoEncontrado "
                            + "    INNER JOIN objeto o2 ON o2.idObjeto = oe2.idObjeto "
                            + "    WHERE c2.idObjetoPerdido = r.idObjetoPerdido AND o2.estado <> 'Reclamado')")) {
                        ps.setString(1, "🕒 En búsqueda");
                        ps.setInt(2, idObjetoEncontrado);
                        ps.setString(3, "✅ Coincidencia encontrada");
                        ps.executeUpdate();
                    }
                }
                
                                String nombreObjeto = "tu objeto", sedeObjeto = "tu sede";
                try (PreparedStatement ps = con.prepareStatement(
                        "SELECT o.nombre, s.nombre FROM objeto_encontrado oe INNER JOIN objeto o ON o.idObjeto = oe.idObjeto "
                        + "INNER JOIN sede s ON s.idSede = o.idSede WHERE oe.idObjetoEncontrado = ?")) {
                    ps.setInt(1, idObjetoEncontrado);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) { nombreObjeto = rs.getString(1); sedeObjeto = rs.getString(2); }
                    }
                }
                String mensaje = "APROBADO".equals(nuevoEstado)
                    ? "¡Tu reclamo de \"" + nombreObjeto + "\" fue aprobado! Acércate al SAE de " + sedeObjeto
                        + " con tu carné y la constancia en Word para recoger tu objeto."
                    : "Tu reclamo de \"" + nombreObjeto + "\" fue rechazado. Motivo: " + motivoRechazo;
                if (mensaje.length() > 255) mensaje = mensaje.substring(0, 252) + "...";
                
                                // Si se aprobó, la notificación lleva a la lista de coincidencias de ese reporte
                String enlace = null;
                if ("APROBADO".equals(nuevoEstado)) {
                    try (PreparedStatement ps = con.prepareStatement(
                            "SELECT r.idObjetoPerdido FROM reporte_objeto_perdido r "
                            + "INNER JOIN coincidencia c ON c.idObjetoPerdido = r.idObjetoPerdido "
                            + "WHERE c.idObjetoEncontrado = ? AND r.idUsuario = ? LIMIT 1")) {
                        ps.setInt(1, idObjetoEncontrado);
                        ps.setInt(2, idUsuario);
                        try (ResultSet rs = ps.executeQuery()) {
                            if (rs.next()) {
                                enlace = "Coincidencias.jsp?accion=coincidenciasPerdidos&idObjetoPerdido=" + rs.getInt(1);
                            }
                        }
                    }
                }
                try (PreparedStatement ps = con.prepareStatement(
                        "INSERT INTO notificacion (idUsuario, mensaje, enlace, fechaEnvio, leida) VALUES (?, ?, ?, CURRENT_DATE(), FALSE)")) {
                    ps.setInt(1, idUsuario); ps.setString(2, mensaje); ps.setString(3, enlace);
                    if (ps.executeUpdate() != 1) { con.rollback(); return false; }
                }
                con.commit();
                return true;
            } catch (SQLException ex) {
                try { con.rollback(); } catch (SQLException rollbackError) { ex.addSuppressed(rollbackError); }
                throw ex;
            }
        } catch (SQLException ex) {
            System.out.println("Error procesando reclamo SAE: " + ex.getMessage());
            return false;
        }
    }

    public List<EvidenciaReclamo> listarEvidenciasPorSolicitud(int idSolicitud) {
        List<EvidenciaReclamo> lista = new ArrayList<>();
        String sql = "SELECT idEvidencia, idSolicitud, urlArchivo, fechaSubida FROM evidencia_reclamo " +
                     "WHERE idSolicitud = ? ORDER BY fechaSubida ASC";
        try (Connection con = ConexionBD.getInstancia().getConexionNueva();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, idSolicitud);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    EvidenciaReclamo e = new EvidenciaReclamo();
                    e.setIdEvidencia(rs.getInt("idEvidencia"));
                    e.setIdSolicitud(rs.getInt("idSolicitud"));
                    e.setUrlArchivo(rs.getString("urlArchivo"));
                    e.setFechaSubida(rs.getDate("fechaSubida"));
                    lista.add(e);
                }
            }
        } catch (SQLException ex) { System.out.println("Error al listar evidencias: " + ex.getMessage()); }
        return lista;
    }
    
        /** Devuelve el id creado (>0); 0 = ya tenías una pendiente; -1 = objeto no registrado;
     *  -2 = objeto ya entregado; -3 = error. */
    public int crearSolicitud(int idUsuario, int idObjeto, String sustento, String urlEvidencia) {
        try (Connection con = ConexionBD.getInstancia().getConexionNueva()) {
            con.setAutoCommit(false);
            try {
                int idObjetoEncontrado;
                try (PreparedStatement ps = con.prepareStatement(
                        "SELECT idObjetoEncontrado FROM objeto_encontrado WHERE idObjetoEncontrado = ? FOR UPDATE")) {
                    ps.setInt(1, idObjeto);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) { con.rollback(); return -1; }
                        idObjetoEncontrado = rs.getInt(1);
                    }
                }
                try (PreparedStatement ps = con.prepareStatement(
                        "SELECT estado FROM solicitud_reclamo WHERE idObjetoEncontrado = ? "
                        + "AND (estado = 'APROBADO' OR (estado = 'PENDIENTE' AND idUsuario = ?)) ORDER BY estado")) {
                    ps.setInt(1, idObjetoEncontrado);
                    ps.setInt(2, idUsuario);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            boolean entregado = "APROBADO".equalsIgnoreCase(rs.getString(1));
                            con.rollback();
                            return entregado ? -2 : 0;
                        }
                    }
                }
                int idSolicitud;
                try (PreparedStatement ps = con.prepareStatement(
                        "INSERT INTO solicitud_reclamo (idObjetoEncontrado, idUsuario, fechaSolicitud, sustentoPropiedad, estado) "
                        + "VALUES (?, ?, CURDATE(), ?, 'PENDIENTE')", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, idObjetoEncontrado);
                    ps.setInt(2, idUsuario);
                    ps.setString(3, sustento);
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        if (!rs.next()) { con.rollback(); return -3; }
                        idSolicitud = rs.getInt(1);
                    }
                }
                if (urlEvidencia != null) {
                    try (PreparedStatement ps = con.prepareStatement(
                            "INSERT INTO evidencia_reclamo (idSolicitud, urlArchivo, fechaSubida) VALUES (?, ?, CURDATE())")) {
                        ps.setInt(1, idSolicitud);
                        ps.setString(2, urlEvidencia);
                        ps.executeUpdate();
                    }
                }
                con.commit();
                return idSolicitud;
            } catch (SQLException ex) {
                try { con.rollback(); } catch (SQLException e2) { ex.addSuppressed(e2); }
                throw ex;
            }
        } catch (SQLException ex) {
            System.out.println("Error al crear solicitud: " + ex.getMessage());
            return -3;
        }
    }
        /** Devuelve {sustento, urlEvidencia} de la solicitud del usuario para ese objeto, o null si no existe. */
    public String[] obtenerSolicitudDeUsuario(int idUsuario, int idObjeto) {
        String sql = "SELECT sr.sustentoPropiedad, "
                + "(SELECT er.urlArchivo FROM evidencia_reclamo er WHERE er.idSolicitud = sr.idSolicitud "
                + " ORDER BY er.idEvidencia LIMIT 1), sr.estado "
                + "FROM solicitud_reclamo sr JOIN objeto_encontrado oe ON sr.idObjetoEncontrado = oe.idObjetoEncontrado "
                + "WHERE sr.idUsuario = ? AND sr.idObjetoEncontrado = ? ORDER BY sr.idSolicitud DESC LIMIT 1";
        try (Connection con = ConexionBD.getInstancia().getConexionNueva();
             PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, idUsuario);
            ps.setInt(2, idObjeto);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new String[]{rs.getString(1), rs.getString(2), rs.getString(3)} : null;
            }
        } catch (SQLException e) {
            System.out.println("Error al buscar la solicitud: " + e.getMessage());
            return null;
        }
    }
}