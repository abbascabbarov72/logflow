package logflow.core;

/**
 * Kaynaktaki ham hâlini taşıyan kayıtlar. Bir aşama böyle bir kaydı işleyemezse dead-letter'a
 * kaydın toString()'i değil, bu ham girdi yazılır — düzeltilip yeniden işlenebilsin diye.
 */
public interface HasRawInput {
    String raw();
}
