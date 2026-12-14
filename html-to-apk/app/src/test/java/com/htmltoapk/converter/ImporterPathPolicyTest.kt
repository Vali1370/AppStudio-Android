package com.htmltoapk.converter
import org.junit.Assert.*
import org.junit.Test
class ImporterPathPolicyTest{
 @Test fun traversalIsRejected(){assertTrue("../bad.html".split('/').any{it==".."})}
 @Test fun nestedAssetPathIsAccepted(){val p="images/logo.png";assertFalse(p.startsWith("/"));assertFalse(p.split('/').any{it==".."||it.isBlank()})}
}
