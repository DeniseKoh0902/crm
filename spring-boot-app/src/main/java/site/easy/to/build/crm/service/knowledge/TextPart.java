package site.easy.to.build.crm.service.knowledge;

/** A piece of an extract. The page prints it as plain text, inside a mark tag if it is highlighted. */
public record TextPart(String text, boolean highlighted) {
}
